package com.panclick.ventas.controller;

import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import org.springframework.security.access.prepost.PreAuthorize;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.panclick.ventas.dto.DatosComprobante;

import com.panclick.ventas.service.ConsultaComprobanteService;
import com.panclick.ventas.service.DescargaComprobanteService;
import com.panclick.ventas.service.ReintentoComprobanteService;

// Expone las operaciones HTTP relacionadas con
// los comprobantes comerciales de Panclick.
@RestController
@RequestMapping("/api/comprobantes")
@PreAuthorize(
    "hasAnyRole('ADMINISTRADOR', 'VENDEDOR', 'CLIENTE')"
)
public class ComprobanteController {

    // DEPENDENCIAS

    private final ConsultaComprobanteService consultas;

    private final DescargaComprobanteService descargas;

    private final ReintentoComprobanteService reintentos;

    // CONSTRUCTOR

    // Inyecta los servicios responsables de consultar,
    // descargar y regenerar comprobantes pendientes.
    public ComprobanteController(

            ConsultaComprobanteService consultas,

            DescargaComprobanteService descargas,

            ReintentoComprobanteService reintentos) {

        this.consultas = consultas;

        this.descargas = descargas;

        this.reintentos = reintentos;
    }

    // CONSULTA PAGINADA

    // Recupera los comprobantes correspondientes
    // al rol y propiedad del usuario autenticado.
    @GetMapping
    public ResponseEntity<DatosComprobante.Pagina> listar(

            @RequestParam(defaultValue = "0")
            int pagina,

            @RequestParam(defaultValue = "20")
            int limite) {

        return ResponseEntity.ok()

            .cacheControl(CacheControl.noStore())

            .body(
                consultas.listar(
                    pagina,
                    limite
                )
            );
    }

    // CONSULTA INDIVIDUAL

    // Recupera la información comercial de
    // un comprobante previamente autorizado.
    @GetMapping("/{id}")
    public ResponseEntity<DatosComprobante.Resumen>
            consultar(
                @PathVariable Long id) {

        return ResponseEntity.ok()

            .cacheControl(CacheControl.noStore())

            .body(
                consultas.consultar(id)
            );
    }

    // CONSULTA ADMINISTRATIVA

    // Permite revisar intentos, errores técnicos
    // y huellas SHA-256 de los comprobantes.
    @GetMapping("/{id}/administracion")
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public ResponseEntity<DatosComprobante.Administracion>
            consultarAdministracion(
                @PathVariable Long id) {

        return ResponseEntity.ok()

            .cacheControl(CacheControl.noStore())

            .body(
                consultas.consultarAdministracion(id)
            );
    }

    // DESCARGA DEL PDF

    // Entrega los bytes del documento después de
    // verificar sus permisos e integridad SHA-256.
    @GetMapping(
        value = "/{id}/pdf",
        produces = MediaType.APPLICATION_PDF_VALUE
    )
    public ResponseEntity<byte[]> descargar(
            @PathVariable Long id) {

        DatosComprobante.Descarga descarga =
            descargas.descargar(id);

        byte[] contenido =
            descarga.contenido();

        HttpHeaders encabezados =
            new HttpHeaders();

        // Identifica el tipo de archivo entregado.
        encabezados.setContentType(
            MediaType.APPLICATION_PDF
        );

        // Solicita al navegador descargar el archivo
        // utilizando su numeración comercial.
        encabezados.setContentDisposition(

            ContentDisposition.attachment()

                .filename(
                    descarga.nombreArchivo()
                )

                .build()
        );

        encabezados.setContentLength(
            contenido.length
        );

        // Evita almacenar documentos privados
        // en cachés compartidas o intermediarias.
        encabezados.setCacheControl(
            CacheControl.noStore()
        );

        encabezados.setPragma("no-cache");

        encabezados.setExpires(0);

        // Impide que el navegador interprete
        // el documento como otro tipo de contenido.
        encabezados.set(
            "X-Content-Type-Options",
            "nosniff"
        );

        return new ResponseEntity<>(

            contenido,

            encabezados,

            HttpStatus.OK
        );
    }

    // REINTENTO ADMINISTRATIVO

    // Solicita un nuevo intento de generación
    // sin modificar la venta original.
    @PostMapping("/{id}/reintentar")
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    public ResponseEntity<DatosComprobante.ResultadoGeneracion>
            reintentar(
                @PathVariable Long id) {

        DatosComprobante.ResultadoGeneracion resultado =
            reintentos.reintentar(id);

        return ResponseEntity.ok()

            .cacheControl(CacheControl.noStore())

            .body(resultado);
    }
}