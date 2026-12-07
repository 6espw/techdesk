package com.techdesk.asset;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.techdesk.TestUsers;
import com.techdesk.auth.SecurityConfig;
import com.techdesk.common.ConflictException;
import com.techdesk.user.Role;

@WebMvcTest(AssetController.class)
@Import(SecurityConfig.class)
class AssetControllerTest {

    private static final String ASSET_BODY = """
            {"assetTag": "TD-LAP-0100", "name": "Test laptop", "assetType": "LAPTOP", "status": "IN_STOCK"}
            """;

    private static final String INTERFACE_BODY = """
            {"interfaceName": "eth0", "macAddress": "02:1A:2B:3C:4D:99", "ipAddress": "10.20.0.99",
             "ipAssignment": "STATIC"}
            """;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AssetService assetService;

    @MockitoBean
    private NetworkInterfaceService networkInterfaceService;

    @Test
    void regularUserCannotCreateAsset() throws Exception {
        mockMvc.perform(post("/api/assets").with(csrf()).with(user(TestUsers.principal(10L, Role.USER)))
                        .contentType(MediaType.APPLICATION_JSON).content(ASSET_BODY))
                .andExpect(status().isForbidden());
        verifyNoInteractions(assetService);
    }

    @Test
    void technicianCanCreateAsset() throws Exception {
        when(assetService.createAsset(any())).thenReturn(sampleAsset());

        mockMvc.perform(post("/api/assets").with(csrf()).with(user(TestUsers.principal(20L, Role.TECHNICIAN)))
                        .contentType(MediaType.APPLICATION_JSON).content(ASSET_BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.assetTag").value("TD-LAP-0100"));
    }

    @Test
    void onlyAdministratorCanDeleteAsset() throws Exception {
        mockMvc.perform(delete("/api/assets/1").with(csrf()).with(user(TestUsers.principal(20L, Role.TECHNICIAN))))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/assets/1").with(csrf()).with(user(TestUsers.principal(30L, Role.ADMIN))))
                .andExpect(status().isNoContent());
        verify(assetService).deleteAsset(1L);
    }

    @Test
    void ipConflictIsReportedAs409() throws Exception {
        when(networkInterfaceService.addInterface(eq(1L), any()))
                .thenThrow(new ConflictException("IP address conflict: 10.20.0.99 is statically assigned to asset TD-SRV-0001"));

        mockMvc.perform(post("/api/assets/1/interfaces").with(csrf())
                        .with(user(TestUsers.principal(20L, Role.TECHNICIAN)))
                        .contentType(MediaType.APPLICATION_JSON).content(INTERFACE_BODY))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(
                        "IP address conflict: 10.20.0.99 is statically assigned to asset TD-SRV-0001"));
    }

    @Test
    void regularUserCannotAddNetworkInterface() throws Exception {
        mockMvc.perform(post("/api/assets/1/interfaces").with(csrf()).with(user(TestUsers.principal(10L, Role.USER)))
                        .contentType(MediaType.APPLICATION_JSON).content(INTERFACE_BODY))
                .andExpect(status().isForbidden());
        verifyNoInteractions(networkInterfaceService);
    }

    private static AssetResponse sampleAsset() {
        return new AssetResponse(1L, "TD-LAP-0100", "Test laptop", AssetType.LAPTOP, AssetStatus.IN_STOCK,
                null, null, null, null, null, null, null, null, List.of(), 0L, null, null);
    }
}
