package com.importadora.repuestos.dto;

/** PIN que dicta el cliente al recibir; el servidor lo verifica con BCrypt. */
public record DeliveryRequest(String pin) {
}
