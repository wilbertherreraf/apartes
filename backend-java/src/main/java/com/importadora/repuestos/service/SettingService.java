package com.importadora.repuestos.service;

/** Configuracion clave/valor del panel; hoy solo la retencion de reservas. */
public interface SettingService {

    int reservationTtlHours();

    int updateReservationTtlHours(int hours);
}
