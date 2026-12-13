package com.panclick.security;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

// Comprueba la identidad y las autoridades del usuario autenticado.
class UsuarioAutenticadoTest {

    // Datos ficticios utilizados en las pruebas.
    private static final Long ID_USUARIO = 1L;
    private static final String CORREO = "prueba@example.com";

    // Prueba 1: Comprueba los tres roles oficiales.
    @Test
    void debeAceptarRolesPermitidos() {

        // AssertTrue comprueba que el resultado sea verdadero.
        assertTrue(
            UsuarioAutenticado.esRolPermitido("ADMINISTRADOR")
        );

        assertTrue(
            UsuarioAutenticado.esRolPermitido("VENDEDOR")
        );

        assertTrue(
            UsuarioAutenticado.esRolPermitido("CLIENTE")
        );
    }

    // Prueba 2: Comprueba el rechazo de roles inválidos.
    @Test
    void debeRechazarRolesNoPermitidos() {

        // AssertFalse comprueba que el resultado sea falso.
        assertFalse(
            UsuarioAutenticado.esRolPermitido("VISITANTE")
        );

        assertFalse(
            UsuarioAutenticado.esRolPermitido("DOMICILIARIO")
        );

        assertFalse(
            UsuarioAutenticado.esRolPermitido("SUPERADMINISTRADOR")
        );

        assertFalse(
            UsuarioAutenticado.esRolPermitido(null)
        );

        assertFalse(
            UsuarioAutenticado.esRolPermitido("")
        );

        assertFalse(
            UsuarioAutenticado.esRolPermitido("administrador")
        );
    }

    // Prueba 3: Comprueba la creación de una identidad válida.
    @Test
    void debeCrearUsuarioAutenticado() {

        UsuarioAutenticado usuario = new UsuarioAutenticado(
            ID_USUARIO,
            CORREO,
            "CLIENTE"
        );

        // Verifica que los atributos se almacenen correctamente.
        assertEquals(ID_USUARIO, usuario.getIdUsuario());
        assertEquals(CORREO, usuario.getCorreo());
        assertEquals("CLIENTE", usuario.getRol());

        // Spring Security reconoce el correo como identificador.
        assertEquals(CORREO, usuario.getName());
    }

    // Prueba 4: Impide crear una identidad con un rol inválido.
    @Test
    void debeImpedirCreacionConRolInvalido() {

        // Conjunto de roles que deben ser rechazados.
        String[] rolesInvalidos = {
            "VISITANTE",
            "DOMICILIARIO",
            "SUPERADMINISTRADOR",
            null,
            "",
            "administrador"
        };

        // Comprueba cada rol mediante el constructor.
        for (String rol : rolesInvalidos) {

            IllegalArgumentException excepcion = assertThrows(
                IllegalArgumentException.class,
                () -> new UsuarioAutenticado(
                    ID_USUARIO,
                    CORREO,
                    rol
                )
            );

            // Verifica el mensaje de la excepción.
            assertEquals(
                "Rol no permitido",
                excepcion.getMessage()
            );
        }
    }

    // Prueba 5: Comprueba que el identificador sea obligatorio.
    @Test
    void debeRechazarIdentificadorNulo() {

        // RequireNonNull debe generar una excepción.
        assertThrows(
            NullPointerException.class,
            () -> new UsuarioAutenticado(
                null,
                CORREO,
                "CLIENTE"
            )
        );
    }

    // Prueba 6: Comprueba que el correo sea obligatorio.
    @Test
    void debeRechazarCorreoNulo() {

        assertThrows(
            NullPointerException.class,
            () -> new UsuarioAutenticado(
                ID_USUARIO,
                null,
                "CLIENTE"
            )
        );
    }

    // Prueba 7: Comprueba las autoridades de Spring Security.
    @Test
    void debeGenerarAutoridadesCorrectas() {

        String[] roles = {
            "ADMINISTRADOR",
            "VENDEDOR",
            "CLIENTE"
        };

        // Crea un usuario ficticio por cada rol permitido.
        for (String rol : roles) {

            UsuarioAutenticado usuario =
                new UsuarioAutenticado(
                    ID_USUARIO,
                    CORREO,
                    rol
                );

            // Cada usuario debe tener una sola autoridad.
            assertEquals(
                1,
                usuario.getAuthorities().size()
            );

            // Comprueba el prefijo ROLE_ utilizado por Spring.
            assertEquals(
                "ROLE_" + rol,
                usuario.getAuthorities()
                    .get(0)
                    .getAuthority()
            );
        }
    }

    // Prueba 8: Reconoce usuarios con el mismo identificador.
    @Test
    void debeReconocerUsuariosConMismoId() {

        UsuarioAutenticado usuarioUno =
            new UsuarioAutenticado(
                1L,
                CORREO,
                "CLIENTE"
            );

        UsuarioAutenticado usuarioDos =
            new UsuarioAutenticado(
                1L,
                "otro@example.com",
                "VENDEDOR"
            );

        // Equals compara los usuarios mediante su ID.
        assertEquals(usuarioUno, usuarioDos);

        // Objetos iguales deben tener el mismo hashCode.
        assertEquals(
            usuarioUno.hashCode(),
            usuarioDos.hashCode()
        );
    }

    // Prueba 9: Diferencia usuarios con identificadores distintos.
    @Test
    void debeDiferenciarUsuariosConDistintoId() {

        UsuarioAutenticado usuarioUno =
            new UsuarioAutenticado(
                1L,
                CORREO,
                "CLIENTE"
            );

        UsuarioAutenticado usuarioDos =
            new UsuarioAutenticado(
                2L,
                "otro@example.com",
                "CLIENTE"
            );

        // AssertNotEquals comprueba que sean usuarios diferentes.
        assertNotEquals(usuarioUno, usuarioDos);
    }
}