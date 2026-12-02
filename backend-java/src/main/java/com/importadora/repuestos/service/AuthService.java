package com.importadora.repuestos.service;

import com.importadora.repuestos.dto.LoginRequest;
import com.importadora.repuestos.dto.TokenResponse;

public interface AuthService {

    TokenResponse login(LoginRequest request);

    TokenResponse refresh(String refreshToken);

    void logout(String refreshToken);
}
