package com.importadora.repuestos.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Usuario del sistema. `password_hash` nunca sale en una respuesta. */
@Entity
@Table(name = "users")
public class UserEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String email;

    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    @Column(nullable = false)
    private String role;

    @Column(nullable = false)
    private boolean active;

    @Column(name = "customer_id")
    private Long customerId;

    @Column(name = "distributor_id")
    private Long distributorId;

    protected UserEntity() {
    }

    public static UserEntity create(
            String email,
            String passwordHash,
            String role,
            boolean active,
            Long customerId,
            Long distributorId) {
        UserEntity user = new UserEntity();
        user.email = email;
        user.passwordHash = passwordHash;
        user.role = role;
        user.active = active;
        user.customerId = customerId;
        user.distributorId = distributorId;
        return user;
    }

    public void update(
            String email,
            String role,
            boolean active,
            Long customerId,
            Long distributorId) {
        this.email = email;
        this.role = role;
        this.active = active;
        this.customerId = customerId;
        this.distributorId = distributorId;
    }

    public void changePasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    public Long getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public String getRole() {
        return role;
    }

    public boolean isActive() {
        return active;
    }

    public Long getCustomerId() {
        return customerId;
    }

    public Long getDistributorId() {
        return distributorId;
    }
}
