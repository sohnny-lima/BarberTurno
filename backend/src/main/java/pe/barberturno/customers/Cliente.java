package pe.barberturno.customers;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.Objects;
import pe.barberturno.users.Usuario;

/**
 * Ficha de un cliente dentro del negocio de la transacción, protegida por RLS FORCE.
 * Los datos locales no actualizan la identidad global (V2-RN-16).
 * @author Sohnny Walter Lima Infanzón
 * @version 2.0
 */
@Entity
@Table(name = "cliente")
public class Cliente {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Solo lectura: el INSERT conserva DEFAULT app_negocio_actual() y RLS WITH CHECK.
    @jakarta.persistence.Column(name = "negocio_id", insertable = false, updatable = false, nullable = false)
    private Long negocioId;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "usuario_id", updatable = false)
    private Usuario usuario;
    @Column(nullable = false, length = 100)
    private String nombre;
    @Column(length = 16)
    private String telefono;
    // V2-08 solo lee el remitente verificado; su escritura llega con el consentimiento (V2-10).
    @Column(name = "wa_id", length = 20, insertable = false, updatable = false)
    private String waId;
    @Column(name = "privacidad_aceptada_en")
    private Instant privacidadAceptadaEn;
    @Column(nullable = false)
    private boolean activo;
    @Column(name = "creado_en", nullable = false, updatable = false)
    private Instant creadoEn;
    @Column(name = "actualizado_en", nullable = false)
    private Instant actualizadoEn;

    @Column(name = "anonimizada_en")
    private Instant anonimizadaEn;

    @Column(name = "nota_equipo", length = 500)
    private String notaEquipo;
    @Column(name = "nota_actualizada_en")
    private Instant notaActualizadaEn;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "nota_actualizada_por")
    private Usuario notaActualizadaPor;

    /** Hidrata la ficha exclusivamente desde JPA. */
    protected Cliente() { }

    /**
     * Copia los datos iniciales de la cuenta sin mantener una sincronización posterior.
     * @param usuario cuenta vinculada, ya persistida
     * @param ahora instante del reloj del servicio
     * @throws NullPointerException si falta la cuenta o el instante
     */
    public Cliente(Usuario usuario, Instant ahora) {
        this.usuario = Objects.requireNonNull(usuario);
        this.nombre = usuario.getNombre();
        this.telefono = usuario.getTelefono();
        this.privacidadAceptadaEn = usuario.getPrivacidadAceptadaEn();
        this.activo = true;
        this.creadoEn = Objects.requireNonNull(ahora);
        this.actualizadoEn = ahora;
    }

    /**
     * Edita solo los datos locales; la identidad y las credenciales permanecen intactas.
     * @param nombre nombre local validado por el DTO
     * @param telefono teléfono local opcional
     * @param ahora instante del reloj del servicio
     * @throws NullPointerException si falta el nombre o el instante
     * @throws pe.barberturno.common.error.NegocioException CONFLICTO si la ficha ya fue anonimizada
     */
    public void actualizarDatos(String nombre, String telefono, Instant ahora) {
        exigirIdentificable();
        this.nombre = Objects.requireNonNull(nombre);
        this.telefono = telefono;
        this.actualizadoEn = Objects.requireNonNull(ahora);
    }

    /**
     * Desactiva el papel de cliente sin modificar la cuenta ni eliminar su historial.
     * @param ahora instante del reloj del servicio
     * @throws NullPointerException si falta el instante
     */
    public void desactivar(Instant ahora) {
        this.actualizadoEn = Objects.requireNonNull(ahora);
        activo = false;
    }

    private void exigirIdentificable() {
        if (anonimizadaEn != null) throw new pe.barberturno.common.error.NegocioException(
                pe.barberturno.common.error.ErrorCodigo.CONFLICTO, "Una ficha anonimizada no admite cambios.");
    }

    /**
     * Identifica una ficha cuyos datos personales fueron retirados de forma irreversible.
     * @return si la ficha fue anonimizada y no admite edición ni editor de notas
     */
    public boolean isAnonimizada() { return anonimizadaEn != null; }

    /**
     * Sustituye las preferencias locales del equipo; el texto en blanco retira la nota.
     * @param texto preferencias de hasta quinientos caracteres, o nulo para borrar
     * @param autor cuenta del integrante autorizado por el servicio
     * @param ahora instante del reloj inyectado
     * @throws pe.barberturno.common.error.NegocioException si la ficha fue anonimizada o el texto excede el límite
     * @throws NullPointerException si falta el autor o el instante
     */
    public void anotar(String texto, Usuario autor, Instant ahora) {
        exigirIdentificable();
        if (texto != null && texto.length() > 500) throw new pe.barberturno.common.error.NegocioException(
                pe.barberturno.common.error.ErrorCodigo.VALIDACION, "La nota admite hasta 500 caracteres.");
        Objects.requireNonNull(autor);
        Objects.requireNonNull(ahora);
        this.notaEquipo = texto == null || texto.isBlank() ? null : texto;
        this.notaActualizadaEn = ahora;
        this.notaActualizadaPor = autor;
        this.actualizadoEn = ahora;
    }

    /** {@return preferencias locales; su proyección exige permiso del equipo} */
    public String getNotaEquipo() { return notaEquipo; }
    /** {@return instante de la última edición o retirada de la nota, o nulo sin ediciones} */
    public Instant getNotaActualizadaEn() { return notaActualizadaEn; }

    /** {@return identificador de ficha, independiente del de la cuenta} */
    public Long getId() { return id; }
    /** {@return cuenta destinataria de avisos; nula en una futura ficha sin cuenta} */
    public Usuario getUsuario() { return usuario; }
    /** {@return nombre local del cliente} */
    public String getNombre() { return nombre; }
    /** {@return teléfono local opcional} */
    public String getTelefono() { return telefono; }
    /** {@return identificador de WhatsApp del remitente verificado, o {@code null} si la ficha no tiene canal} */
    public String getWaId() { return waId; }
    /** {@return consentimiento copiado al crear la ficha} */
    public Instant getPrivacidadAceptadaEn() { return privacidadAceptadaEn; }
    /** {@return si la ficha permite actuar como cliente en este negocio} */
    public boolean isActivo() { return activo; }
}
