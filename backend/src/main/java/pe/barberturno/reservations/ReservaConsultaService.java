package pe.barberturno.reservations;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pe.barberturno.audit.AuditoriaRepository;
import pe.barberturno.audit.dto.AuditoriaDto;
import pe.barberturno.common.config.ReglasNegocioService;
import pe.barberturno.common.error.ErrorCodigo;
import pe.barberturno.common.error.NegocioException;
import pe.barberturno.common.security.UsuarioAutenticado;
import pe.barberturno.common.web.PaginaDto;
import pe.barberturno.reservations.dto.ReservaDto;
import pe.barberturno.users.Rol;

/**
 * Consultas RF-11/13/17 con autorización en servidor, fechas de Lima y proyección mínima RNF-12.
 * @author Sohnny Walter Lima Infanzón
 * @version 2.0
 */
@Service
@Transactional(readOnly = true)
public class ReservaConsultaService {
    private final pe.barberturno.common.tenancy.ProveedorNegocioActual negocio;
    private final ReservaRepository reservas;
    private final AuditoriaRepository auditorias;
    private final ReservaAutorizacion autorizacion;
    private final Clock reloj;
    private final ReglasNegocioService reglasNegocio;

    /**
     * Mantiene accesibles las relaciones durante autorización y proyección, con reloj inyectado.
     * @param negocio ámbito de la petición, adicional a la barrera RLS
     * @param reservas persistencia paginada con carga de relaciones y conteo separados
     * @param autorizacion política única para recursos concretos
     * @param reloj fuente del instante de evaluación de permisos
     * @param reglasNegocio ventanas RN-07/12 leídas del negocio dentro de la transacción
     * @param auditorias historial RF-17 con carga de actores
     */
    public ReservaConsultaService(ReservaRepository reservas, ReservaAutorizacion autorizacion,
            Clock reloj, ReglasNegocioService reglasNegocio, AuditoriaRepository auditorias, pe.barberturno.common.tenancy.ProveedorNegocioActual negocio) {
        this.negocio = negocio;
        this.reservas = reservas;
        this.auditorias = auditorias;
        this.autorizacion = autorizacion;
        this.reloj = reloj;
        this.reglasNegocio = reglasNegocio;
    }

    /**
     * Limita la búsqueda al propietario CLIENTE; los días opcionales son inclusivos en Lima.
     * @param actor identidad vigente del propietario
     * @param estado estado opcional, incluidos los terminales
     * @param desde primer día opcional
     * @param hasta último día opcional
     * @param pagina índice desde cero
     * @param tamano cantidad entre 1 y 100
     * @return reservas propias por inicio ascendente e identidad para desempatar
     * @throws NegocioException si el rol no es CLIENTE, el rango está invertido o la página es inválida
     */
    public PaginaDto<ReservaDto> mias(UsuarioAutenticado actor, EstadoReserva estado,
            LocalDate desde, LocalDate hasta, int pagina, int tamano) {
        if (actor.rol() != Rol.CLIENTE) throw prohibido();
        ReservaFiltros.validarRango(desde, hasta, false);
        return consultar(actor, actor.id(), null, null, estado, desde, hasta, pagina, tamano, null, null);
    }

    /**
     * Consulta agenda e historial operativo; BARBERO solo ve su perfil y ADMIN filtra globalmente.
     * Solicitar otro perfil o clienteId como BARBERO se rechaza con PROHIBIDO, sin revelar existencia.
     * @param actor identidad vigente del personal
     * @param desde primer día obligatorio
     * @param hasta último día obligatorio; máximo 366 días inclusivos
     * @param barberoId perfil opcional para ADMIN o el propio para BARBERO
     * @param servicioId servicio opcional
     * @param estado estado opcional
     * @param clienteId propietario opcional exclusivo de ADMIN
     * @param pagina índice desde cero
     * @param tamano cantidad entre 1 y 100
     * @return página autorizada ordenada por inicio e identidad
     * @throws NegocioException si el rol, perfil o filtro no está autorizado, el rango o la página es inválido
     */
    public PaginaDto<ReservaDto> listar(UsuarioAutenticado actor, LocalDate desde, LocalDate hasta,
            Long barberoId, Long servicioId, EstadoReserva estado, Long clienteId, int pagina, int tamano) {
        return listar(actor, desde, hasta, barberoId, servicioId, estado, clienteId, pagina, tamano, null, null);
    }

    /**
     * Consulta la agenda con búsqueda literal o ficha local; solo ADMIN puede usar esos filtros adicionales.
     * Las búsquedas se normalizan antes de validar y las fichas ajenas quedan excluidas por negocioId y RLS.
     * @param actor identidad vigente del personal
     * @param desde primer día obligatorio
     * @param hasta último día obligatorio; máximo 366 días inclusivos
     * @param barberoId perfil opcional para ADMIN o el propio para BARBERO
     * @param servicioId servicio opcional
     * @param estado estado opcional
     * @param clienteId propietario opcional exclusivo de ADMIN
     * @param pagina índice desde cero
     * @param tamano cantidad entre 1 y 100
     * @param q búsqueda opcional de 2 a 60 caracteres en el nombre, teléfono o código de reserva
     * @param fichaId ficha local opcional del negocio actual, exclusiva de ADMIN
     * @return página autorizada ordenada por inicio e identidad
     * @throws NegocioException si un filtro excede permisos, q/fichaId/página son inválidos o el rango es inválido
     */
    public PaginaDto<ReservaDto> listar(UsuarioAutenticado actor, LocalDate desde, LocalDate hasta,
            Long barberoId, Long servicioId, EstadoReserva estado, Long clienteId, int pagina, int tamano,
            String q, Long fichaId) {
        String texto = q == null || q.isBlank() ? null : q.trim();
        if (actor.rol() == Rol.BARBERO) {
            long propio = actor.barberoId().orElseThrow(ReservaConsultaService::prohibido);
            if (clienteId != null || fichaId != null || texto != null
                    || barberoId != null && barberoId != propio) throw prohibido();
            barberoId = propio;
        } else if (actor.rol() != Rol.ADMIN) {
            throw prohibido();
        }
        if (texto != null && (texto.length() < 2 || texto.length() > 60)) {
            throw new NegocioException(ErrorCodigo.VALIDACION,
                    "La búsqueda debe tener entre 2 y 60 caracteres.");
        }
        if (fichaId != null && fichaId <= 0) {
            throw new NegocioException(ErrorCodigo.VALIDACION, "La ficha debe ser válida.");
        }
        ReservaFiltros.validarRango(desde, hasta, true);
        return consultar(actor, clienteId, barberoId, servicioId, estado, desde, hasta, pagina, tamano,
                texto, fichaId);
    }

    /**
     * Oculta uniformemente reservas inexistentes y ajenas según CP-02.
     * @param actor identidad autenticada que recibirá los permisos y datos mínimos
     * @param id identidad solicitada
     * @return detalle autorizado con instantes de Lima
     * @throws NegocioException NO_ENCONTRADO si no existe o el actor no puede verla
     */
    public ReservaDto detalle(UsuarioAutenticado actor, long id) {
        var reserva = reservas.buscarDetalle(id).orElseThrow(ReservaConsultaService::noEncontrado);
        if (!autorizacion.puedeVer(actor, reserva)) throw noEncontrado();
        return ReservaDto.desde(reserva, actor, reloj.instant(), reglasNegocio.reservas());
    }

    /**
     * Consulta RF-17 solo para ADMIN o barbero asignado, ocultando recursos ajenos con 404.
     * @param actor identidad revalidada por seguridad
     * @param id reserva cuyo historial se solicita
     * @return cambios en orden cronológico con sus actores y fechas de Lima
     * @throws NegocioException NO_ENCONTRADO si no existe o es ajena; PROHIBIDO para su CLIENTE propietario
     */
    public List<AuditoriaDto> auditoria(UsuarioAutenticado actor, long id) {
        var reserva = reservas.buscarDetalle(id).orElseThrow(ReservaConsultaService::noEncontrado);
        if (!autorizacion.puedeVer(actor, reserva)) throw noEncontrado();
        if (actor.rol() == Rol.CLIENTE) throw prohibido();
        return auditorias.buscarHistorial(id).stream().map(AuditoriaDto::desde).toList();
    }

    private PaginaDto<ReservaDto> consultar(UsuarioAutenticado actor, Long clienteId, Long barberoId,
            Long servicioId, EstadoReserva estado, LocalDate desde, LocalDate hasta, int pagina, int tamano,
            String q, Long fichaId) {
        if (pagina < 0 || tamano < 1 || tamano > 100) {
            throw new NegocioException(ErrorCodigo.VALIDACION,
                    "La página debe ser al menos 0 y el tamaño debe estar entre 1 y 100.");
        }
        var filtros = ReservaFiltros.criterio(negocio.negocioActual().orElseThrow(), clienteId, barberoId,
                servicioId, estado, desde, hasta, fichaId, q);
        var resultado = reservas.findAll(filtros, PageRequest.of(pagina, tamano, Sort.by("inicio", "id")));
        var ahora = reloj.instant();
        var parametros = reglasNegocio.reservas();
        return PaginaDto.desde(resultado.map(r -> ReservaDto.desde(r, actor, ahora, parametros)));
    }

    private static NegocioException prohibido() {
        return new NegocioException(ErrorCodigo.PROHIBIDO, "No tiene permiso para consultar estas reservas.");
    }

    private static NegocioException noEncontrado() {
        return new NegocioException(ErrorCodigo.NO_ENCONTRADO, "La reserva no existe.");
    }
}
