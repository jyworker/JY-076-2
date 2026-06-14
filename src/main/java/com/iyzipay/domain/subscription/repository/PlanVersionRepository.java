package com.iyzipay.domain.subscription.repository;

import com.iyzipay.domain.subscription.model.entity.PlanVersion;

import java.time.ZonedDateTime;
import java.util.List;
import java.util.Optional;

public interface PlanVersionRepository {

    Optional<PlanVersion> findByVersionId(String versionId);

    Optional<PlanVersion> findLatestByPlanReferenceCode(String planReferenceCode);

    List<PlanVersion> findAllByPlanReferenceCode(String planReferenceCode);

    Optional<PlanVersion> findByPlanReferenceCodeAndVersion(String planReferenceCode, int version);

    List<PlanVersion> findEffectiveAt(ZonedDateTime dateTime);

    PlanVersion save(PlanVersion planVersion);
}
