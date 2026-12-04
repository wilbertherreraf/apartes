package com.importadora.repuestos.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/**
 * Configuracion clave/valor del panel. En este alcance solo se usa
 * `reservation_ttl_hours`; el valor se guarda como texto y se parsea en el servicio.
 */
@Entity
@Table(name = "app_settings")
public class AppSettingEntity {

    @Id
    @Column(name = "key", nullable = false)
    private String key;

    @Column(nullable = false)
    private String value;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    protected AppSettingEntity() {
    }

    public static AppSettingEntity of(String key, String value) {
        AppSettingEntity setting = new AppSettingEntity();
        setting.key = key;
        setting.value = value;
        setting.updatedAt = Instant.now();
        return setting;
    }

    public void changeValue(String value) {
        this.value = value;
        this.updatedAt = Instant.now();
    }

    public String getKey() {
        return key;
    }

    public String getValue() {
        return value;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
