package pe.barberturno.auth;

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
 * Identidad federada vinculada a una cuenta de usuario (V2-DA-127).
 * Tabla de plataforma sin RLS que almacena el sujeto único e inmutable del proveedor externo.
 * @author Sohnny Walter Lima Infanzón
 * @version 1.0
 */
@Entity
@Table(name = "identidad_externa")
public class IdentidadExterna {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "usuario_id", nullable = false)
    private Usuario usuario;

    @Column(name = "proveedor", nullable = false, length = 32)
    private String proveedor;

    @Column(name = "sujeto", nullable = false, length = 255)
    private String sujeto;

    @Column(name = "correo_proveedor", nullable = false, length = 254)
    private String correoProveedor;

    @Column(name = "creado_en", nullable = false)
    private Instant creadoEn;

    @Column(name = "ultimo_uso_en", nullable = false)
    private Instant ultimoUsoEn;

    /**
     * Constructor protegido para hidratación mediante JPA.
     */
    protected IdentidadExterna() {
    }

    /**
     * Crea una identidad externa federada para vincular con un usuario.
     * @param usuario cuenta de usuario existente no nula
     * @param proveedor identificador del proveedor externo (p. ej. GOOGLE)
     * @param sujeto identificador único e inmutable provisto por el proveedor (claim sub)
     * @param correoProveedor correo electrónico informado por el proveedor externo
     * @param ahora instante de creación y primer uso
     * @throws NullPointerException si algún parámetro es nulo
     */
    public IdentidadExterna(Usuario usuario, String proveedor, String sujeto, String correoProveedor, Instant ahora) {
        this.usuario = Objects.requireNonNull(usuario, "usuario");
        this.proveedor = Objects.requireNonNull(proveedor, "proveedor");
        this.sujeto = Objects.requireNonNull(sujeto, "sujeto");
        this.correoProveedor = Objects.requireNonNull(correoProveedor, "correoProveedor");
        this.creadoEn = Objects.requireNonNull(ahora, "ahora");
        this.ultimoUsoEn = ahora;
    }

    /**
     * Actualiza la marca temporal del último inicio de sesión con este proveedor.
     * @param ahora instante de uso aportado por el reloj de negocio
     * @throws NullPointerException si el instante es nulo
     */
    public void registrarUso(Instant ahora) {
        this.ultimoUsoEn = Objects.requireNonNull(ahora, "ahora");
    }

    /**
     * {@return identificador persistente de la identidad externa}
     */
    public Long getId() {
        return id;
    }

    /**
     * {@return cuenta de usuario a la que pertenece esta identidad federada}
     */
    public Usuario getUsuario() {
        return usuario;
    }

    /**
     * {@return nombre del proveedor de identidad externo}
     */
    public String getProveedor() {
        return proveedor;
    }

    /**
     * {@return identificador único del usuario en el proveedor externo (claim sub)}
     */
    public String getSujeto() {
        return sujeto;
    }

    /**
     * {@return correo del usuario registrado en el proveedor al momento de la vinculación}
     */
    public String getCorreoProveedor() {
        return correoProveedor;
    }

    /**
     * {@return instante en que se vinculó la cuenta con el proveedor}
     */
    public Instant getCreadoEn() {
        return creadoEn;
    }

    /**
     * {@return instante del último acceso exitoso utilizando este proveedor}
     */
    public Instant getUltimoUsoEn() {
        return ultimoUsoEn;
    }
}
