package pe.barberturno.common.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import pe.barberturno.support.RelojAjustable;
import tools.jackson.databind.json.JsonMapper;

/**
 * Orden de las capas en el filtro: con el tope global agotado no se reservan claves de IP (revisión Codex 178-1).
 * @author Sohnny Walter Lima Infanzón
 * @version 2.0
 */
class LimitadorRegistroFilterTest {
    private final LimitadorRegistro limitador = new LimitadorRegistro(new RelojAjustable(), 5, 20, 3, 2, 3, 1000);
    private final LimitadorRegistroFilter filtro = new LimitadorRegistroFilter(limitador,
            new RespuestaSeguridad(new JsonMapper()));

    @Test
    void globalAgotado_rechazaIpsNuevasSinQueElMapaCrezca() throws Exception {
        assertThat(enviar("10.0.0.1", "/api/registro-negocio").getStatus()).isEqualTo(200);
        assertThat(enviar("10.0.0.2", "/api/registro-negocio").getStatus()).isEqualTo(200);
        int claves = limitador.clavesRegistradas();
        for (int i = 3; i < 50; i++) {
            var respuesta = enviar("10.0.0." + i, "/api/registro-negocio");
            assertThat(respuesta.getStatus()).isEqualTo(429);
            assertThat(respuesta.getHeader("Retry-After")).isNotBlank();
        }
        assertThat(limitador.clavesRegistradas()).isEqualTo(claves);
    }

    @Test
    void rutasQueNoSonDeRegistro_niLecturas_noCuentan() throws Exception {
        for (int i = 0; i < 10; i++) {
            assertThat(enviar("10.1.0.1", "/api/auth/login").getStatus()).isEqualTo(200);
        }
        var lectura = new MockHttpServletRequest("GET", "/api/mis-negocios");
        lectura.setServletPath("/api/mis-negocios");
        var respuesta = new MockHttpServletResponse();
        filtro.doFilter(lectura, respuesta, new MockFilterChain());
        assertThat(respuesta.getStatus()).isEqualTo(200);
        assertThat(limitador.clavesRegistradas()).isZero();
    }

    @Test
    void unaSolaIpBloqueada_noConsumeElTopeGlobal() throws Exception {
        var limitadorAmplio = new LimitadorRegistro(new RelojAjustable(), 5, 20, 3, 10, 3, 1000);
        var filtroAmplio = new LimitadorRegistroFilter(limitadorAmplio, new RespuestaSeguridad(new JsonMapper()));
        for (int i = 0; i < 40; i++) {
            enviar(filtroAmplio, "10.9.0.1", "/api/registro-negocio");
        }
        // 5 admitidos de la IP saturada: quedan 5 globales para otras IP.
        for (int i = 2; i <= 6; i++) {
            assertThat(enviar(filtroAmplio, "10.9.0." + i, "/api/registro-negocio").getStatus()).isEqualTo(200);
        }
        assertThat(enviar(filtroAmplio, "10.9.0.7", "/api/registro-negocio").getStatus()).isEqualTo(429);
    }

    private MockHttpServletResponse enviar(String ip, String ruta) throws Exception {
        return enviar(filtro, ip, ruta);
    }

    private MockHttpServletResponse enviar(LimitadorRegistroFilter destino, String ip, String ruta) throws Exception {
        var peticion = new MockHttpServletRequest("POST", ruta);
        peticion.setServletPath(ruta);
        peticion.setRemoteAddr(ip);
        var respuesta = new MockHttpServletResponse();
        destino.doFilter(peticion, respuesta, new MockFilterChain());
        return respuesta;
    }
}
