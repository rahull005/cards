package com.example.POC.repository;

import com.example.POC.entity.SreMapping;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface SreMappingRepository
        extends JpaRepository<SreMapping, Long> {

    Optional<SreMapping> findBySreAndActiveTrue(
            String sre
    );
}