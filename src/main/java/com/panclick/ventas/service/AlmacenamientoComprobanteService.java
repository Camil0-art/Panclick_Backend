package com.panclick.ventas.service;

import java.io.IOException;
import java.io.InputStream;

import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;

import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;

import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;

// Gestiona el almacenamiento privado de los
// comprobantes PDF generados por Panclick.
//
// Las rutas y nombres son determinados exclusivamente
// por el servidor, sin utilizar nombres del cliente.
@Service
public class AlmacenamientoComprobanteService {

    // CONSTANTES

    // Tamaño máximo inicial de un comprobante: 20 MiB.
    private static final int TAMANO_MAXIMO =
        20 * 1024 * 1024;

    // Formato permitido para los nombres internos.
    private static final String FORMATO_ARCHIVO =
        "comprobante-[1-9][0-9]{0,18}-"
        + "[0-9a-f]{8}-[0-9a-f]{4}-"
        + "[0-9a-f]{4}-[0-9a-f]{4}-"
        + "[0-9a-f]{12}\\.pdf";

    // DEPENDENCIAS

    private final IntegridadArchivoService integridad;

    private final Path directorioPrivado;

    // CONSTRUCTOR

    // Configura el directorio privado correspondiente
    // al entorno activo de Spring Boot.
    public AlmacenamientoComprobanteService(

            IntegridadArchivoService integridad,

            Environment entorno,

            @Value("${panclick.almacenamiento.comprobantes:"
                + "${PANCLICK_DIRECTORIO_COMPROBANTES:}}")
            String directorioBase) {

        this.integridad = integridad;

        String perfil = determinarPerfil(entorno);

        if (directorioBase.isBlank()) {

            if ("produccion".equals(perfil)) {

                throw new IllegalStateException(
                    "Debe configurar el almacenamiento "
                    + "privado de producción"
                );
            }

            directorioBase = Path.of(
                System.getProperty("user.home"),
                "PanclickDatos",
                "comprobantes"
            ).toString();
        }

        Path base = Path.of(directorioBase);

        if (!base.isAbsolute()) {

            throw new IllegalArgumentException(
                "El directorio de comprobantes "
                + "debe ser una ruta absoluta"
            );
        }

        this.directorioPrivado =
            base.normalize().resolve(perfil);

        validarUbicacionPrivada();
    }

    // RESULTADO DEL ALMACENAMIENTO

    // Contiene los datos que posteriormente
    // serán registrados en MySQL.
    public record ArchivoAlmacenado(

        String rutaRelativa,

        String hashSha256,

        long tamanoBytes

    ) {
    }

    // ALMACENAMIENTO DEL PDF

    // Escribe el documento en un archivo temporal,
    // verifica su integridad y lo mueve a su destino.
    public ArchivoAlmacenado guardar(
            Long idComprobante,
            byte[] contenido)
            throws IOException {

        validarIdentificador(idComprobante);

        validarPdf(contenido);

        prepararDirectorio();

        String nombreArchivo =
            "comprobante-"
            + idComprobante
            + "-"
            + UUID.randomUUID()
            + ".pdf";

        Path destino =
            resolverRuta(nombreArchivo);

        String hash =
            integridad.calcularSha256(contenido);

        Path temporal = Files.createTempFile(
            directorioPrivado,
            "generacion-",
            ".tmp"
        );

        try {

            // Escribe todos los bytes del documento.
            escribirArchivo(
                temporal,
                contenido
            );

            // Comprueba el contenido realmente escrito.
            byte[] contenidoEscrito =
                leerLimitado(temporal);

            if (!integridad.verificarSha256(
                    contenidoEscrito,
                    hash)) {

                throw new IOException(
                    "El archivo temporal no supera "
                    + "la verificación de integridad"
                );
            }

            // Impide sobrescribir un archivo existente.
            if (Files.exists(
                    destino,
                    LinkOption.NOFOLLOW_LINKS)) {

                throw new IOException(
                    "El destino del comprobante ya existe"
                );
            }

            // Publica el archivo mediante un movimiento
            // atómico dentro del mismo directorio.
            Files.move(
                temporal,
                destino,
                StandardCopyOption.ATOMIC_MOVE
            );

            return new ArchivoAlmacenado(

                nombreArchivo,

                hash,

                contenido.length
            );

        } finally {

            // Elimina el temporal si todavía existe.
            Files.deleteIfExists(temporal);
        }
    }

    // RECUPERACIÓN DEL PDF

    // Recupera exactamente los bytes que serán
    // entregados durante una descarga autorizada.
    public byte[] recuperarVerificado(
            Long idComprobante,
            String rutaRelativa,
            String hashEsperado)
            throws IOException {

        validarIdentificador(idComprobante);

        validarPertenencia(
            idComprobante,
            rutaRelativa
        );

        comprobarDirectoriosSinEnlaces(
            directorioPrivado
        );

        Path archivo =
            resolverRuta(rutaRelativa);

        byte[] contenido =
            leerLimitado(archivo);

        validarPdf(contenido);

        if (!integridad.verificarSha256(
                contenido,
                hashEsperado)) {

            throw new IOException(
                "El comprobante no supera "
                + "la verificación de integridad"
            );
        }

        return contenido;
    }

    // LIMPIEZA DE ARCHIVOS NO CONFIRMADOS

    // Elimina exclusivamente un archivo creado
    // durante una generación cuya transacción
    // fue revertida de manera confirmada.
    //
    // No debe utilizarse para anular comprobantes.
    public void eliminarNoConfirmado(
            Long idComprobante,
            ArchivoAlmacenado archivo)
            throws IOException {

        if (archivo == null) {

            return;
        }

        validarIdentificador(idComprobante);

        validarPertenencia(
            idComprobante,
            archivo.rutaRelativa()
        );

        comprobarDirectoriosSinEnlaces(
            directorioPrivado
        );

        Path destino =
            resolverRuta(archivo.rutaRelativa());

        if (!Files.exists(
                destino,
                LinkOption.NOFOLLOW_LINKS)) {

            return;
        }

        // Verifica que corresponda al archivo original
        // antes de permitir su eliminación.
        recuperarVerificado(

            idComprobante,

            archivo.rutaRelativa(),

            archivo.hashSha256()
        );

        Files.delete(destino);
    }

    // ESCRITURA SEGURA

    // Escribe el contenido completo y solicita
    // su sincronización con el almacenamiento.
    private void escribirArchivo(
            Path archivo,
            byte[] contenido)
            throws IOException {

        try (
            FileChannel canal = FileChannel.open(

                archivo,

                StandardOpenOption.WRITE,

                StandardOpenOption.TRUNCATE_EXISTING,

                LinkOption.NOFOLLOW_LINKS
            )
        ) {

            ByteBuffer buffer =
                ByteBuffer.wrap(contenido);

            while (buffer.hasRemaining()) {

                canal.write(buffer);
            }

            canal.force(true);
        }
    }

    // LECTURA LIMITADA

    // Impide cargar archivos excesivamente grandes
    // y rechaza enlaces simbólicos.
    private byte[] leerLimitado(Path archivo)
            throws IOException {

        if (!Files.isRegularFile(
                archivo,
                LinkOption.NOFOLLOW_LINKS)) {

            throw new IOException(
                "El archivo solicitado no está disponible"
            );
        }

        try (
            InputStream entrada = Files.newInputStream(

                archivo,

                StandardOpenOption.READ,

                LinkOption.NOFOLLOW_LINKS
            )
        ) {

            byte[] contenido =
                entrada.readNBytes(TAMANO_MAXIMO + 1);

            if (contenido.length == 0
                    || contenido.length > TAMANO_MAXIMO) {

                throw new IOException(
                    "El tamaño del archivo no es válido"
                );
            }

            return contenido;
        }
    }

    // PREPARACIÓN DEL DIRECTORIO

    // Crea el directorio cuando sea necesario y
    // comprueba que no existan enlaces simbólicos.
    private void prepararDirectorio()
            throws IOException {

        comprobarDirectoriosSinEnlaces(
            directorioPrivado
        );

        Files.createDirectories(
            directorioPrivado
        );

        comprobarDirectoriosSinEnlaces(
            directorioPrivado
        );

        if (!Files.isDirectory(
                directorioPrivado,
                LinkOption.NOFOLLOW_LINKS)) {

            throw new IOException(
                "El almacenamiento privado no está disponible"
            );
        }
    }

    // VALIDACIÓN DE DIRECTORIOS

    // Revisa los componentes de la ruta para
    // rechazar enlaces simbólicos existentes.
    private void comprobarDirectoriosSinEnlaces(
            Path directorio)
            throws IOException {

        Path actual = directorio.getRoot();

        for (Path componente : directorio) {

            actual = actual.resolve(componente);

            if (Files.isSymbolicLink(actual)) {

                throw new IOException(
                    "No se permiten enlaces simbólicos "
                    + "en el almacenamiento privado"
                );
            }

            if (Files.exists(
                    actual,
                    LinkOption.NOFOLLOW_LINKS)

                    && !Files.isDirectory(
                        actual,
                        LinkOption.NOFOLLOW_LINKS)) {

                throw new IOException(
                    "La ruta de almacenamiento no es válida"
                );
            }
        }
    }

    // RESOLUCIÓN DE RUTAS

    // Solo admite nombres de archivos generados
    // mediante el formato interno de Panclick.
    private Path resolverRuta(String rutaRelativa) {

        if (rutaRelativa == null
                || !rutaRelativa.matches(FORMATO_ARCHIVO)) {

            throw new IllegalArgumentException(
                "La ruta interna del comprobante no es válida"
            );
        }

        Path resultado =
            directorioPrivado
                .resolve(rutaRelativa)
                .normalize();

        if (!directorioPrivado.equals(
                resultado.getParent())) {

            throw new IllegalArgumentException(
                "Acceso fuera del almacenamiento privado"
            );
        }

        return resultado;
    }

    // VALIDACIÓN DE PERTENENCIA

    // Comprueba que el archivo corresponda
    // al identificador del comprobante solicitado.
    private void validarPertenencia(
            Long idComprobante,
            String rutaRelativa) {

        if (rutaRelativa == null
                || !rutaRelativa.startsWith(
                    "comprobante-" + idComprobante + "-")) {

            throw new IllegalArgumentException(
                "El archivo no pertenece al comprobante"
            );
        }
    }

    // VALIDACIÓN DEL PDF

    // Comprueba el tamaño y la cabecera del archivo.
    // La cabecera por sí sola no garantiza que
    // todo el documento PDF sea estructuralmente válido.
    private void validarPdf(byte[] contenido) {

        if (contenido == null
                || contenido.length < 5
                || contenido.length > TAMANO_MAXIMO) {

            throw new IllegalArgumentException(
                "El tamaño del PDF no es válido"
            );
        }

        if (contenido[0] != '%'
                || contenido[1] != 'P'
                || contenido[2] != 'D'
                || contenido[3] != 'F'
                || contenido[4] != '-') {

            throw new IllegalArgumentException(
                "El archivo no contiene una cabecera PDF válida"
            );
        }
    }

    // VALIDACIÓN DEL IDENTIFICADOR

    private void validarIdentificador(Long idComprobante) {

        if (idComprobante == null
                || idComprobante <= 0) {

            throw new IllegalArgumentException(
                "El identificador del comprobante no es válido"
            );
        }
    }

    // SEPARACIÓN DE ENTORNOS

    // Impide utilizar simultáneamente perfiles
    // que puedan mezclar documentos de distintos entornos.
    private String determinarPerfil(Environment entorno) {

        String[] perfiles =
            entorno.getActiveProfiles();

        if (perfiles.length == 0) {

            return "desarrollo";
        }

        if (perfiles.length != 1) {

            throw new IllegalStateException(
                "Debe existir un único perfil activo "
                + "para almacenar comprobantes"
            );
        }

        return switch (perfiles[0]) {

            case "desarrollo" -> "desarrollo";

            case "pruebas" -> "pruebas";

            case "produccion" -> "produccion";

            default -> throw new IllegalStateException(
                "Perfil de almacenamiento no reconocido"
            );
        };
    }

    // VALIDACIÓN DE LA UBICACIÓN

    // Evita almacenar documentos dentro del
    // directorio de ejecución del backend.
    private void validarUbicacionPrivada() {

        Path directorioAplicacion =
            Path.of(System.getProperty("user.dir"))
                .toAbsolutePath()
                .normalize();

        if (directorioPrivado.startsWith(
                directorioAplicacion)) {

            throw new IllegalArgumentException(
                "Los comprobantes deben almacenarse "
                + "fuera del directorio de la aplicación"
            );
        }
    }
}