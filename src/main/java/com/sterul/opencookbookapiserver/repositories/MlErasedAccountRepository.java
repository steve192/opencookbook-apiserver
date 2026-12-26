package com.sterul.opencookbookapiserver.repositories;

import org.springframework.data.jpa.repository.JpaRepository;

import com.sterul.opencookbookapiserver.entities.ml.MlErasedAccount;

public interface MlErasedAccountRepository extends JpaRepository<MlErasedAccount, Long> {
}
