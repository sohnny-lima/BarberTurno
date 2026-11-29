package pe.barberturno.billing;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;
import pe.barberturno.users.Rol;

/** Alta bloqueada en el perfil con el registro SaaS deshabilitado. */
@TestPropertySource(properties = "barberturno.saas.registro-abierto=false")
class RegistroCerradoIT extends SuscripcionPruebaBase {
    @Test
    void registroCerrado_rechazaAltaPublicaYAutenticada() throws Exception {
        var publico = http(anonima(), "POST", "/api/registro-negocio",
                """
                        {"nombreNegocio":"Ficticia","slug":"cerrado","nombre":"Persona ficticia",
                         "correo":"cerrado@ejemplo.test","telefono":null,
                         "password":"ClaveDueña123","aceptaTerminos":true}
                        """);
        assertThat(publico.statusCode()).isEqualTo(409);
        assertThat(mapper.readTree(publico.body()).get("codigo").asString()).isEqualTo("REGISTRO_CERRADO");
        var propietario = cuenta("registro-cerrado", Rol.ADMIN);
        var autenticado = http(sesion(propietario), "POST", "/api/mis-negocios",
                "{\"nombreNegocio\":\"Ficticia\",\"slug\":\"cerrado\"}");
        assertThat(autenticado.statusCode()).isEqualTo(409);
        assertThat(mapper.readTree(autenticado.body()).get("codigo").asString()).isEqualTo("REGISTRO_CERRADO");
        assertThat(jdbc.queryForObject("select count(*) from negocio where slug='cerrado'", Long.class)).isZero();
    }
}
