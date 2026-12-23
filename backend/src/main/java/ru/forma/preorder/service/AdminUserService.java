package ru.forma.preorder.service;

import ru.forma.preorder.dto.Dtos;
import ru.forma.preorder.repository.PreorderRepository;
import ru.forma.preorder.repository.UserRepository;

import java.util.List;
import java.util.Map;

public class AdminUserService {
    private final UserRepository userRepository;
    private final PreorderRepository preorderRepository;

    public AdminUserService(UserRepository userRepository, PreorderRepository preorderRepository) {
        this.userRepository = userRepository;
        this.preorderRepository = preorderRepository;
    }

    public List<Dtos.AdminUserResponse> getAll() {
        Map<Long, long[]> counts = preorderRepository.countPreordersByUser();
        return userRepository.findAllOrderByIdAsc().stream()
                .map(u -> {
                    long[] c = counts.getOrDefault(u.id(), new long[]{0L, 0L});
                    return Dtos.AdminUserResponse.from(u, c[0], c[1]);
                })
                .toList();
    }
}
