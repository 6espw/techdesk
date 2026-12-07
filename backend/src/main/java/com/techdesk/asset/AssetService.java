package com.techdesk.asset;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.techdesk.auth.AuthenticatedUser;
import com.techdesk.common.BusinessRuleException;
import com.techdesk.common.ConflictException;
import com.techdesk.common.PageResponse;
import com.techdesk.common.ResourceNotFoundException;
import com.techdesk.common.SortValidator;
import com.techdesk.common.TextNormalizer;
import com.techdesk.ticket.TicketRepository;
import com.techdesk.user.User;
import com.techdesk.user.UserRepository;

/**
 * Asset inventory. Staff manage all assets; regular users can only see the assets
 * assigned to them (so they can pick one when reporting a problem).
 */
@Service
public class AssetService {

    private static final Set<String> SORTABLE_PROPERTIES = Set.of(
            "id", "assetTag", "name", "assetType", "status", "location", "warrantyExpiresOn", "createdAt", "updatedAt");

    private final AssetRepository assetRepository;
    private final UserRepository userRepository;
    private final TicketRepository ticketRepository;

    public AssetService(AssetRepository assetRepository, UserRepository userRepository,
                        TicketRepository ticketRepository) {
        this.assetRepository = assetRepository;
        this.userRepository = userRepository;
        this.ticketRepository = ticketRepository;
    }

    @Transactional(readOnly = true)
    public PageResponse<AssetResponse> findAssets(AssetFilter filter, Pageable pageable, AuthenticatedUser currentUser) {
        SortValidator.requireAllowed(pageable, SORTABLE_PROPERTIES);
        // Regular users only ever see their own equipment, whatever filter they send.
        Long assignedUserId = currentUser.isStaff() ? filter.assignedUserId() : currentUser.getId();
        Page<AssetResponse> page = assetRepository.findAll(matching(filter, assignedUserId), pageable)
                .map(AssetResponse::from);
        return PageResponse.from(page);
    }

    @Transactional(readOnly = true)
    public AssetResponse getAsset(Long id, AuthenticatedUser currentUser) {
        Asset asset = findAsset(id);
        boolean assignedToCurrentUser = asset.getAssignedUser() != null
                && asset.getAssignedUser().getId().equals(currentUser.getId());
        if (!currentUser.isStaff() && !assignedToCurrentUser) {
            // 404 rather than 403, so users cannot probe which asset IDs exist.
            throw new ResourceNotFoundException("Asset", id);
        }
        return AssetResponse.from(asset);
    }

    @Transactional
    public AssetResponse createAsset(AssetRequest request) {
        String assetTag = normalizeAssetTag(request.assetTag());
        Asset asset = new Asset(assetTag, request.name().trim(), request.assetType(), request.status());
        applyRequest(asset, request);
        return AssetResponse.from(assetRepository.save(asset));
    }

    @Transactional
    public AssetResponse updateAsset(Long id, AssetRequest request) {
        Asset asset = findAsset(id);
        applyRequest(asset, request);
        return AssetResponse.from(assetRepository.saveAndFlush(asset));
    }

    /** Only assets without ticket history can be deleted; others should be RETIRED. */
    @Transactional
    public void deleteAsset(Long id) {
        Asset asset = findAsset(id);
        if (ticketRepository.existsByAssetId(id)) {
            throw new ConflictException("Asset " + asset.getAssetTag()
                    + " is linked to tickets. Set its status to RETIRED instead of deleting it.");
        }
        assetRepository.delete(asset);
    }

    private Asset findAsset(Long id) {
        return assetRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Asset", id));
    }

    private void applyRequest(Asset asset, AssetRequest request) {
        String assetTag = normalizeAssetTag(request.assetTag());
        String serialNumber = TextNormalizer.trimToNull(request.serialNumber());

        assetRepository.findByAssetTag(assetTag)
                .filter(other -> !other.getId().equals(asset.getId()))
                .ifPresent(other -> {
                    throw new ConflictException("Asset tag " + assetTag + " is already in use");
                });
        if (serialNumber != null) {
            assetRepository.findBySerialNumber(serialNumber)
                    .filter(other -> !other.getId().equals(asset.getId()))
                    .ifPresent(other -> {
                        throw new ConflictException("Serial number " + serialNumber
                                + " is already registered for asset " + other.getAssetTag());
                    });
        }
        if (request.purchaseDate() != null && request.warrantyExpiresOn() != null
                && request.warrantyExpiresOn().isBefore(request.purchaseDate())) {
            throw new BusinessRuleException("The warranty cannot expire before the purchase date");
        }

        asset.setAssetTag(assetTag);
        asset.setName(request.name().trim());
        asset.setAssetType(request.assetType());
        asset.setStatus(request.status());
        asset.setManufacturer(TextNormalizer.trimToNull(request.manufacturer()));
        asset.setModel(TextNormalizer.trimToNull(request.model()));
        asset.setSerialNumber(serialNumber);
        asset.setLocation(TextNormalizer.trimToNull(request.location()));
        asset.setAssignedUser(findAssignableUser(request.assignedUserId()));
        asset.setPurchaseDate(request.purchaseDate());
        asset.setWarrantyExpiresOn(request.warrantyExpiresOn());
        asset.setNotes(TextNormalizer.trimToNull(request.notes()));
    }

    private User findAssignableUser(Long userId) {
        if (userId == null) {
            return null;
        }
        User user = userRepository.findById(userId).orElseThrow(() -> new ResourceNotFoundException("User", userId));
        if (!user.isActive()) {
            throw new BusinessRuleException("Assets cannot be assigned to a deactivated user");
        }
        return user;
    }

    private static String normalizeAssetTag(String assetTag) {
        return assetTag.trim().toUpperCase(Locale.ROOT);
    }

    /** Builds the WHERE clause for the optional list filters. */
    private static Specification<Asset> matching(AssetFilter filter, Long assignedUserId) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (assignedUserId != null) {
                predicates.add(cb.equal(root.get("assignedUser").get("id"), assignedUserId));
            }
            if (filter.type() != null) {
                predicates.add(cb.equal(root.get("assetType"), filter.type()));
            }
            if (filter.status() != null) {
                predicates.add(cb.equal(root.get("status"), filter.status()));
            }
            if (StringUtils.hasText(filter.search())) {
                String pattern = "%" + filter.search().trim().toLowerCase(Locale.ROOT) + "%";

                // Assets that have an interface with a matching IP, MAC or hostname.
                Subquery<Long> matchingInterfaces = query.subquery(Long.class);
                Root<NetworkInterface> networkInterface = matchingInterfaces.from(NetworkInterface.class);
                matchingInterfaces.select(networkInterface.get("asset").get("id")).where(cb.or(
                        cb.like(cb.lower(networkInterface.get("ipAddress")), pattern),
                        cb.like(cb.lower(networkInterface.get("macAddress")), pattern),
                        cb.like(cb.lower(networkInterface.get("hostname")), pattern)));

                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("assetTag")), pattern),
                        cb.like(cb.lower(root.get("name")), pattern),
                        cb.like(cb.lower(root.get("serialNumber")), pattern),
                        root.get("id").in(matchingInterfaces)));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }
}
