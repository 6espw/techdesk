package com.techdesk.asset;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface AssetRepository extends JpaRepository<Asset, Long>, JpaSpecificationExecutor<Asset> {

    Optional<Asset> findByAssetTag(String assetTag);

    Optional<Asset> findBySerialNumber(String serialNumber);

    long countByStatus(AssetStatus status);

    List<Asset> findTop10ByWarrantyExpiresOnBetweenAndStatusNotOrderByWarrantyExpiresOnAsc(
            LocalDate from, LocalDate to, AssetStatus excludedStatus);

    /** All assets whose warranty ends in the given period (for the scheduled warranty alert). */
    List<Asset> findByWarrantyExpiresOnBetweenAndStatusNotOrderByWarrantyExpiresOnAsc(
            LocalDate from, LocalDate to, AssetStatus excludedStatus);
}
