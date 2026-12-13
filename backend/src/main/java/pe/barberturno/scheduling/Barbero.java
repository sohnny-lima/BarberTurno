package pe.barberturno.scheduling;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import pe.barberturno.users.Usuario;

/**
 * Perfil de atención de un negocio vinculado a una cuenta del personal (RN-26).
 * Copia inicialmente nombre y teléfono de la cuenta a los datos locales; su estado controla RN-06.
 * La cuenta se fija al crear el perfil y no se reasigna (V2-DA-39, también impuesto por PostgreSQL).
 * @author Sohnny Walter Lima Infanzón
 * @version 2.0
 */
@Entity
@Table(name = "barbero")
public class Barbero {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Solo lectura: el INSERT conserva DEFAULT app_negocio_actual() y RLS WITH CHECK.
    @jakarta.persistence.Column(name = "negocio_id", insertable = false, updatable = false, nullable = false)
    private Long negocioId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "usuario_id", nullable = false, updatable = false)
    private Usuario usuario;

    @Column(name = "nombre_visible", nullable = false, length = 100)
    private String nombreVisible;

    @Column(name = "telefono_contacto", length = 16)
    private String telefonoContacto;

    @Column(name = "especialidad", nullable = false, length = 100)
    private String especialidad;

    @Column(name = "activo", nullable = false)
    private boolean activo;

    @Column(name = "foto_version", length = 16)
    private String fotoVersion;

    @Column(name = "creado_en", nullable = false)
    private Instant creadoEn;

    @Column(name = "actualizado_en", nullable = false)
    private Instant actualizadoEn;

    /**
     * Constructor exclusivo de JPA para hidratar la entidad; no se usa desde el código de aplicación.
     */
    protected Barbero() {
    }

    /**
     * Crea un perfil y copia nombre y teléfono de la cuenta como datos iniciales del negocio.
     * @param usuario cuenta vinculada por usuario_id; no nula; el perfil de barbero también puede pertenecer a
     * ADMIN
     * @param especialidad texto descriptivo de hasta 100 caracteres; no restringe los servicios que puede
     * atender (C-12)
     * @param creadoEn instante absoluto de creación, aportado por el Clock del servicio y persistido como
     * timestamptz; no nulo
     * @throws NullPointerException si faltan cuenta, nombre inicial, especialidad o instante de creación
     */
    public Barbero(Usuario usuario, String especialidad, Instant creadoEn) {
        this.usuario = Objects.requireNonNull(usuario, "usuario");
        this.nombreVisible = Objects.requireNonNull(usuario.getNombre(), "nombreVisible");
        this.telefonoContacto = usuario.getTelefono();
        this.especialidad = Objects.requireNonNull(especialidad, "especialidad");
        this.activo = true;
        this.creadoEn = Objects.requireNonNull(creadoEn, "creadoEn");
        this.actualizadoEn = creadoEn;
    }

    /**
     * Retira perfil de nuevas reservas RN-06 y conserva fila histórica RN-16.
     * @param actualizadoEn instante absoluto del último cambio, aportado por el Clock del servicio; no nulo
     * @throws NullPointerException si un dato indicado como no nulo está ausente
     */
    public void desactivar(Instant actualizadoEn) {
        this.actualizadoEn = Objects.requireNonNull(actualizadoEn, "actualizadoEn");
        activo = false;
    }

    /**
     * Habilita perfil para nuevas reservas RN-06; no cambia el estado de la cuenta vinculada.
     * @param actualizadoEn instante absoluto del último cambio, aportado por el Clock del servicio; no nulo
     * @throws NullPointerException si un dato indicado como no nulo está ausente
     */
    public void activar(Instant actualizadoEn) {
        this.actualizadoEn = Objects.requireNonNull(actualizadoEn, "actualizadoEn");
        activo = true;
    }

    /**
     * Modifica la descripción profesional sin tocar identidad, estado ni reservas RN-16.
     * @param especialidad descripción validada de hasta 100 caracteres
     * @param actualizadoEn instante del cambio aportado por Clock
     * @throws NullPointerException si falta descripción o instante
     */
    public void editarEspecialidad(String especialidad, Instant actualizadoEn) {
        this.especialidad = Objects.requireNonNull(especialidad, "especialidad");
        this.actualizadoEn = Objects.requireNonNull(actualizadoEn, "actualizadoEn");
    }

    /**
     * Anota qué foto está vigente; la imagen se guarda aparte, en la misma transacción (V2-DA-179).
     * @param fotoVersion versión de 16 hexadecimales, o nula al retirar la foto
     * @param actualizadoEn instante del cambio aportado por Clock
     * @throws NullPointerException si falta el instante
     */
    public void cambiarFoto(String fotoVersion, Instant actualizadoEn) {
        this.fotoVersion = fotoVersion;
        this.actualizadoEn = Objects.requireNonNull(actualizadoEn, "actualizadoEn");
    }

    /** {@return versión de la foto vigente, o nula si el perfil no tiene} */
    public String getFotoVersion() { return fotoVersion; }

    /**
     * Edita los datos profesionales del negocio sin modificar la identidad global (V2-DA-31).
     * @param nombreVisible nombre local validado, de hasta 100 caracteres
     * @param telefonoContacto teléfono local opcional
     * @param especialidad descripción profesional de hasta 100 caracteres
     * @param actualizadoEn instante del cambio aportado por el reloj
     * @throws NullPointerException si falta nombre, especialidad o instante
     */
    public void editarPerfil(String nombreVisible, String telefonoContacto, String especialidad, Instant actualizadoEn) {
        this.nombreVisible = Objects.requireNonNull(nombreVisible, "nombreVisible");
        this.telefonoContacto = telefonoContacto;
        editarEspecialidad(especialidad, actualizadoEn);
    }

    /** {@return nombre que presenta este negocio, independiente de la cuenta global} */
    public String getNombreVisible() { return nombreVisible; }

    /** {@return contacto local opcional, independiente del teléfono de la cuenta} */
    public String getTelefonoContacto() { return telefonoContacto; }

    /** {@return identificador persistente generado por V1; nulo hasta persistir la entidad} */
    public Long getId() {
        return id;
    }

    /**
     * {@return cuenta vinculada por usuario_id; no nula; el perfil de barbero también puede pertenecer a
     * ADMIN}
     */
    public Usuario getUsuario() {
        return usuario;
    }

    /**
     * {@return texto descriptivo de hasta 100 caracteres; no restringe los servicios que puede atender
     * (C-12)}
     */
    public String getEspecialidad() {
        return especialidad;
    }

    /** {@return estado de habilitación lógica; false conserva la fila histórica según RN-16} */
    public boolean isActivo() {
        return activo;
    }

    /**
     * {@return instante absoluto de creación, aportado por el Clock del servicio y persistido como
     * timestamptz; no nulo}
     */
    public Instant getCreadoEn() {
        return creadoEn;
    }

    /** {@return instante absoluto del último cambio, aportado por el Clock del servicio; no nulo} */
    public Instant getActualizadoEn() {
        return actualizadoEn;
    }
}
