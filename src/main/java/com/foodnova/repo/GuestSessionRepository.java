package com.foodnova.repo;

import com.foodnova.domain.GuestSession;
import org.springframework.data.jpa.repository.JpaRepository;

public interface GuestSessionRepository extends JpaRepository<GuestSession, String> {
}
