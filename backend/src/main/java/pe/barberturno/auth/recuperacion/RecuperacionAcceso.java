package pe.barberturno.auth.recuperacion;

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
 * Capacidad global de un solo uso para recuperar la contraseña de una cuenta.
 * Solo conserva el hash SHA-256 del token recibido.
 * @author Sohnny Walter Lima Infanzón
 * @version 2.0
 */
@Entity
@Table(name = "recuperacion_acceso")
public class RecuperacionAcceso {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "usuario_id", nullable = false)
    private Usuario usuario;

    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.CHAR)
    @Column(name = "token_hash", columnDefinition = "char(64)", nullable = false,
            unique = true, length = 64)
    private String tokenHash;

    @Column(name = "creado_en", nullable = false)
    private Instant creadoEn;

    @Column(name = "expira_en", nullable = false)
    private Instant expiraEn;

    @Column(name = "usado_en")
    private Instant usadoEn;

    /**
     * Constructor exclusivo de JPA para reconstruir una capacidad persistida.
     */
    protected RecuperacionAcceso() {
    }

    /**
     * Crea una capacidad con el hash, la cuenta y los instantes ya calculados por el servicio.
     * @param usuario cuenta destinataria activa
     * @param tokenHash SHA-256 hexadecimal del secreto, nunca su valor original
     * @param creadoEn instante suministrado por el Clock
     * @param expiraEn vencimiento posterior a la creación
     * @throws NullPointerException si falta una referencia o instante obligatorio
     */
    public RecuperacionAcceso(Usuario usuario, String tokenHash, Instant creadoEn, Instant expiraEn) {
        this.usuario = Objects.requireNonNull(usuario);
        this.tokenHash = Objects.requireNonNull(tokenHash);
        this.creadoEn = Objects.requireNonNull(creadoEn);
        this.expiraEn = Objects.requireNonNull(expiraEn);
    }

    /**
     * Marca la capacidad como consumida en el instante aportado por el servicio.
     * @param instante instante del reloj de negocio
     * @throws NullPointerException si falta el instante
     */
    public void marcarUsado(Instant instante) {
        usadoEn = Objects.requireNonNull(instante);
    }

    /** {@return identificador persistente de la capacidad} */
    public Long getId() { return id; }

    /** {@return cuenta global propietaria del enlace} */
    public Usuario getUsuario() { return usuario; }

    /** {@return SHA-256 hexadecimal, nunca el token en claro} */
    public String getTokenHash() { return tokenHash; }

    /** {@return instante de creación determinado por el Clock} */
    public Instant getCreadoEn() { return creadoEn; }

    /** {@return instante de vencimiento} */
    public Instant getExpiraEn() { return expiraEn; }

    /** {@return instante de consumo o nulo mientras no se haya usado} */
    public Instant getUsadoEn() { return usadoEn; }
}
