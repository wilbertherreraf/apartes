package com.importadora.repuestos.service;

import com.importadora.repuestos.dto.UserRequest;
import com.importadora.repuestos.dto.UserResponse;
import org.springframework.data.domain.Page;

public interface UserService {

    Page<UserResponse> search(Boolean active, String query, int page, int size);

    UserResponse create(UserRequest request);

    UserResponse update(Long id, Long currentUserId, UserRequest request);
}
