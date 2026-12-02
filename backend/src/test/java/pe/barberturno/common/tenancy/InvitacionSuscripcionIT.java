package pe.barberturno.common.tenancy;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Timestamp;
import java.time.Duration;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** V2-DA-172: capacidades vigentes con sesión y CSRF, sin escrituras cuando vence la suscripción. */
class InvitacionSuscripcionIT extends PlataformaPruebaBase {
    @ParameterizedTest
    @ValueSource(strings = {"PILOTO", "PRUEBA", "ACTIVA", "GRACIA", "VENCIDA_PRUEBA", "VENCIDA_PAGADA"})
    void aceptar_compruebaVigenciaDelNegocioDestino_sinCambiosAlVencer(String estado) throws Exception {
        var persona = cuenta("destino");
        var sesion = login("destino");
        String enlace = emitir("destino");
        configurar(estado);
        var cuentasAntes = jdbc.queryForList("select * from usuario order by id");
        var membresiasAntes = jdbc.queryForList("select * from membresia order by id");
        var invitacionAntes = jdbc.queryForMap("select * from invitacion where correo='destino@ejemplo.test'");

        var respuesta = http(sesion, "POST", enlace + "/aceptacion", null, token(sesion));
        if (estado.startsWith("VENCIDA")) {
            assertThat(respuesta.statusCode()).isEqualTo(409);
            assertThat(mapper.readTree(respuesta.body()).get("codigo").asString()).isEqualTo("SUSCRIPCION_VENCIDA");
            assertThat(jdbc.queryForMap("select * from invitacion where correo='destino@ejemplo.test'"))
                    .usingRecursiveComparison().isEqualTo(invitacionAntes);
            assertThat(jdbc.queryForList("select * from membresia order by id")).isEqualTo(membresiasAntes);
            assertThat(membresias.findByNegocioIdAndUsuarioId(a, persona.getId())).isEmpty();
        } else {
            assertThat(respuesta.statusCode()).isEqualTo(200);
            assertThat(membresias.findByNegocioIdAndUsuarioId(a, persona.getId())).isPresent();
            assertThat(jdbc.queryForObject("select estado from invitacion where correo='destino@ejemplo.test'",
                    String.class)).isEqualTo("ACEPTADA");
        }
        assertThat(jdbc.queryForList("select * from usuario order by id")).isEqualTo(cuentasAntes);
        assertThat(membresias.findByNegocioIdAndUsuarioId(b, persona.getId())).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"PILOTO", "PRUEBA", "ACTIVA", "GRACIA", "VENCIDA_PRUEBA", "VENCIDA_PAGADA"})
    void registrar_compruebaVigenciaAntesDeCrearCuenta_yConservaPendiente(String estado) throws Exception {
        String enlace = emitir("nuevo");
        configurar(estado);
        var cuentasAntes = jdbc.queryForList("select * from usuario order by id");
        var membresiasAntes = jdbc.queryForList("select * from membresia order by id");
        var invitacionAntes = jdbc.queryForMap("select * from invitacion where correo='nuevo@ejemplo.test'");

        // Gemini g181: el registro con invitación lo hace un visitante sin sesión, como en RegistroInvitadoIT.
        var visitante = anonima();
        assertThat(http(visitante, "GET", "/api/auth/sesion", null, null).statusCode()).isEqualTo(401);
        var respuesta = http(visitante, "POST", enlace + "/registro", RegistroInvitadoIT.DATOS, token(visitante));
        if (estado.startsWith("VENCIDA")) {
            assertThat(respuesta.statusCode()).isEqualTo(409);
            assertThat(visitante.cookies().getCookieStore().getCookies())
                    .noneMatch(c -> c.getName().equals("BT_SESION"));
            assertThat(mapper.readTree(respuesta.body()).get("codigo").asString()).isEqualTo("SUSCRIPCION_VENCIDA");
            assertThat(jdbc.queryForList("select * from usuario order by id")).isEqualTo(cuentasAntes);
            assertThat(jdbc.queryForList("select * from membresia order by id")).isEqualTo(membresiasAntes);
            assertThat(jdbc.queryForMap("select * from invitacion where correo='nuevo@ejemplo.test'"))
                    .usingRecursiveComparison().isEqualTo(invitacionAntes);
            assertThat(usuarios.findByCorreo("nuevo@ejemplo.test")).isEmpty();
        } else {
            assertThat(respuesta.statusCode()).isEqualTo(201);
            var cuenta = usuarios.findByCorreo("nuevo@ejemplo.test").orElseThrow();
            assertThat(membresias.findByNegocioIdAndUsuarioId(a, cuenta.getId())).isPresent();
            assertThat(membresias.findByNegocioIdAndUsuarioId(b, cuenta.getId())).isEmpty();
            assertThat(jdbc.queryForObject("select estado from invitacion where correo='nuevo@ejemplo.test'",
                    String.class)).isEqualTo("ACEPTADA");
        }
    }

    private String emitir(String alias) throws Exception {
        var respuesta = http(titular, "POST", "/api/n/a/invitaciones",
                "{\"correo\":\"" + alias + "@ejemplo.test\",\"rol\":\"BARBERO\"}", token(titular));
        assertThat(respuesta.statusCode()).isEqualTo(201);
        return mapper.readTree(respuesta.body()).get("enlaceInvitacion").asString();
    }

    private void configurar(String estado) {
        String modalidad = switch (estado) {
            case "PILOTO" -> "PILOTO";
            case "PRUEBA", "VENCIDA_PRUEBA" -> "PRUEBA";
            default -> "PAGADA";
        };
        var ahora = reloj.instant();
        var fin = switch (estado) {
            case "VENCIDA_PRUEBA" -> ahora;
            case "VENCIDA_PAGADA" -> ahora.minus(Duration.ofDays(3));
            case "GRACIA" -> ahora;
            default -> ahora.plus(Duration.ofDays(1));
        };
        jdbc.update("""
                update suscripcion set modalidad=?, prueba_inicio=?, prueba_fin=?, periodo_fin=?
                where negocio_id=?
                """, modalidad, Timestamp.from(ahora.minus(Duration.ofDays(1))), Timestamp.from(fin),
                Timestamp.from(fin), a);
        // El otro negocio queda PILOTO: la regla debe consultar el destino de la invitación.
    }
}
