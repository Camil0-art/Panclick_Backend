
// Paquete de las pruebas del módulo de usuarios.
package com.panclick.usuarios.service;

// Permite manejar listas y resultados opcionales.
import java.util.List;
import java.util.Optional;

// Anotaciones utilizadas para ejecutar las pruebas.
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

// Importa la entidad y el repositorio de roles.
import com.panclick.usuarios.model.Rol;
import com.panclick.usuarios.repository.RolRepository;

// Herramientas de JUnit para comprobar resultados.
import static org.junit.jupiter.api.Assertions.*;

// Herramientas de Mockito para simular dependencias.
import static org.mockito.Mockito.*;

// Pruebas unitarias del servicio de roles.
class RolServiceTest {

    // Repositorio simulado para evitar utilizar MySQL.
    private RolRepository rolRepository;

    // Servicio que se desea comprobar.
    private RolService rolService;

    // Prepara las dependencias antes de cada prueba.
    @BeforeEach
    void preparar() {

        rolRepository = mock(RolRepository.class);

        rolService = new RolService(rolRepository);
    }

    // Crea un rol ficticio para utilizarlo en las pruebas.
    private Rol crearRol(Long id, String nombre) {

        Rol rol = new Rol();

        rol.setIdRol(id);
        rol.setNombre(nombre);

        return rol;
    }

    // Prueba 1: Buscar un rol válido mediante su ID.
    @Test
    void debeBuscarRolPorId() {

        Rol rol = crearRol(1L, "ADMINISTRADOR");

        when(rolRepository.findById(1L))
            .thenReturn(Optional.of(rol));

        Rol resultado = rolService.buscarPorId(1L);

        assertSame(rol, resultado);
        assertEquals("ADMINISTRADOR", resultado.getNombre());

        verify(rolRepository).findById(1L);
    }

    // Prueba 2: Rechazar un identificador inexistente.
    @Test
    void debeRechazarRolInexistentePorId() {

        when(rolRepository.findById(99L))
            .thenReturn(Optional.empty());

        assertThrows(
            IllegalArgumentException.class,
            () -> rolService.buscarPorId(99L)
        );
    }

    // Prueba 3: Rechazar un rol no oficial almacenado en MySQL.
    @Test
    void debeRechazarRolNoPermitidoPorId() {

        Rol rol = crearRol(4L, "DOMICILIARIO");

        when(rolRepository.findById(4L))
            .thenReturn(Optional.of(rol));

        assertThrows(
            IllegalArgumentException.class,
            () -> rolService.buscarPorId(4L)
        );
    }

    // Prueba 4: Buscar el rol ADMINISTRADOR.
    @Test
    void debeBuscarAdministrador() {

        Rol rol = crearRol(1L, "ADMINISTRADOR");

        when(rolRepository.findByNombre("ADMINISTRADOR"))
            .thenReturn(Optional.of(rol));

        assertSame(
            rol,
            rolService.buscarPorNombre("ADMINISTRADOR")
        );
    }

    // Prueba 5: Buscar el rol VENDEDOR.
    @Test
    void debeBuscarVendedor() {

        Rol rol = crearRol(2L, "VENDEDOR");

        when(rolRepository.findByNombre("VENDEDOR"))
            .thenReturn(Optional.of(rol));

        assertSame(
            rol,
            rolService.buscarPorNombre("VENDEDOR")
        );
    }

    // Prueba 6: Buscar CLIENTE sin exigir autenticación.
    // Es necesario durante el registro público de usuarios.
    @Test
    void debeBuscarCliente() {

        Rol rol = crearRol(3L, "CLIENTE");

        when(rolRepository.findByNombre("CLIENTE"))
            .thenReturn(Optional.of(rol));

        assertSame(
            rol,
            rolService.buscarPorNombre("CLIENTE")
        );
    }

    // Prueba 7: Rechazar un rol oficial que no existe en MySQL.
    @Test
    void debeRechazarRolInexistentePorNombre() {

        when(rolRepository.findByNombre("CLIENTE"))
            .thenReturn(Optional.empty());

        assertThrows(
            IllegalArgumentException.class,
            () -> rolService.buscarPorNombre("CLIENTE")
        );
    }

    // Prueba 8: Rechazar nombres de roles no permitidos.
    @Test
    void debeRechazarNombresNoPermitidos() {

        String[] nombresInvalidos = {
            "VISITANTE",
            "DOMICILIARIO",
            "SUPERADMINISTRADOR",
            "administrador",
            "",
            null
        };

        // Comprueba cada nombre inválido.
        for (String nombre : nombresInvalidos) {

            assertThrows(
                IllegalArgumentException.class,
                () -> rolService.buscarPorNombre(nombre)
            );
        }

        // No debe consultar MySQL si el nombre es inválido.
        verifyNoInteractions(rolRepository);
    }

    // Prueba 9: Listar exclusivamente los roles oficiales.
    @Test
    void debeListarSolamenteRolesPermitidos() {

        Rol administrador = crearRol(1L, "ADMINISTRADOR");
        Rol vendedor = crearRol(2L, "VENDEDOR");
        Rol cliente = crearRol(3L, "CLIENTE");

        Rol visitante = crearRol(4L, "VISITANTE");
        Rol domiciliario = crearRol(5L, "DOMICILIARIO");

        when(rolRepository.findAll())
            .thenReturn(List.of(
                administrador,
                vendedor,
                cliente,
                visitante,
                domiciliario
            ));

        List<Rol> resultado = rolService.listarRoles();

        assertEquals(3, resultado.size());

        assertEquals(
            List.of(administrador, vendedor, cliente),
            resultado
        );
    }

    // Prueba 10: Devolver una lista vacía si no existen roles.
    @Test
    void debeDevolverListaVacia() {

        when(rolRepository.findAll())
            .thenReturn(List.of());

        assertTrue(rolService.listarRoles().isEmpty());
    }
}
