package com.techdesk.asset;

import jakarta.validation.Valid;

import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.techdesk.auth.AuthenticatedUser;
import com.techdesk.common.PageResponse;

/**
 * Assets and their network interfaces. Tickets of an asset: {@code GET /api/tickets?assetId=}.
 */
@RestController
@RequestMapping("/api/assets")
public class AssetController {

    private final AssetService assetService;
    private final NetworkInterfaceService networkInterfaceService;

    public AssetController(AssetService assetService, NetworkInterfaceService networkInterfaceService) {
        this.assetService = assetService;
        this.networkInterfaceService = networkInterfaceService;
    }

    /** Staff see all assets; regular users see only the assets assigned to them. */
    @GetMapping
    public PageResponse<AssetResponse> findAssets(
            AssetFilter filter,
            @PageableDefault(sort = "assetTag") Pageable pageable,
            @AuthenticationPrincipal AuthenticatedUser currentUser) {
        return assetService.findAssets(filter, pageable, currentUser);
    }

    @GetMapping("/{id}")
    public AssetResponse getAsset(@PathVariable Long id, @AuthenticationPrincipal AuthenticatedUser currentUser) {
        return assetService.getAsset(id, currentUser);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN', 'TECHNICIAN')")
    public AssetResponse createAsset(@Valid @RequestBody AssetRequest request) {
        return assetService.createAsset(request);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'TECHNICIAN')")
    public AssetResponse updateAsset(@PathVariable Long id, @Valid @RequestBody AssetRequest request) {
        return assetService.updateAsset(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('ADMIN')")
    public void deleteAsset(@PathVariable Long id) {
        assetService.deleteAsset(id);
    }

    @PostMapping("/{assetId}/interfaces")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN', 'TECHNICIAN')")
    public NetworkInterfaceResponse addInterface(@PathVariable Long assetId,
                                                 @Valid @RequestBody NetworkInterfaceRequest request) {
        return networkInterfaceService.addInterface(assetId, request);
    }

    @PutMapping("/{assetId}/interfaces/{interfaceId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'TECHNICIAN')")
    public NetworkInterfaceResponse updateInterface(@PathVariable Long assetId, @PathVariable Long interfaceId,
                                                    @Valid @RequestBody NetworkInterfaceRequest request) {
        return networkInterfaceService.updateInterface(assetId, interfaceId, request);
    }

    @DeleteMapping("/{assetId}/interfaces/{interfaceId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAnyRole('ADMIN', 'TECHNICIAN')")
    public void deleteInterface(@PathVariable Long assetId, @PathVariable Long interfaceId) {
        networkInterfaceService.deleteInterface(assetId, interfaceId);
    }
}
