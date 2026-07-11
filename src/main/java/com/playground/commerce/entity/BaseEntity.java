package com.playground.commerce.entity;

import jakarta.persistence.Column;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.MappedSuperclass;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.proxy.HibernateProxy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.Instant;
import java.util.Objects;

/**
 * Shared identity and audit columns for every persisted entity.
 *
 * <p>Equality is defined <em>solely</em> on the primary key, and only for entities that have
 * one. Lombok's {@code @Data} would instead generate field-wise equality, which initialises
 * lazy collections and breaks {@code Set} membership for managed entities — so entities in
 * this project use {@code @Getter}/{@code @Setter} and inherit equality from here.
 */
@Getter
@Setter
@MappedSuperclass
@EntityListeners(AuditingEntityListener.class)
public abstract class BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @CreatedDate
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @LastModifiedDate
    @Column(nullable = false)
    private Instant updatedAt;

    /** True until the entity has been persisted and assigned an identifier. */
    public boolean isNew() {
        return id == null;
    }

    @Override
    public final boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (other == null) {
            return false;
        }
        // Unwrap Hibernate proxies before comparing types, or a lazy reference never equals its target.
        Class<?> thisType = effectiveClass(this);
        Class<?> otherType = effectiveClass(other);
        if (!thisType.equals(otherType)) {
            return false;
        }

        BaseEntity that = (BaseEntity) other;
        // Two unsaved entities are only equal if they are the same object, handled above.
        return id != null && Objects.equals(id, that.getId());
    }

    @Override
    public final int hashCode() {
        // Constant per type: the hash must not change when a transient entity is assigned an id.
        return effectiveClass(this).hashCode();
    }

    private static Class<?> effectiveClass(Object entity) {
        return entity instanceof HibernateProxy proxy
                ? proxy.getHibernateLazyInitializer().getPersistentClass()
                : entity.getClass();
    }
}
