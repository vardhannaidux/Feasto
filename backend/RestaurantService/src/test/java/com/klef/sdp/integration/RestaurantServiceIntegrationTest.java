package com.klef.sdp.integration;

import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.klef.sdp.dto.AvailabilityRequest;
import com.klef.sdp.dto.MenuItemRequest;
import com.klef.sdp.dto.MenuItemResponse;
import com.klef.sdp.dto.RestaurantRequest;
import com.klef.sdp.dto.RestaurantResponse;
import com.klef.sdp.repository.MenuRepository;
import com.klef.sdp.repository.RestaurantRepository;

@SpringBootTest
@AutoConfigureMockMvc(addFilters = false)
class RestaurantServiceIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private RestaurantRepository restaurantRepository;

    @Autowired
    private MenuRepository menuRepository;

    @BeforeEach
    void setUp() {
        menuRepository.deleteAll();
        restaurantRepository.deleteAll();
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        "admin@feasto.com",
                        null,
                        List.of(new SimpleGrantedAuthority("ROLE_SUPER_ADMIN"))));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("Complete End-to-End Integration Flow: Create Restaurant, Add Menu, Validate Item, Toggle Availability, and Query")
    void testCompleteRestaurantAndMenuLifecycleIntegration() throws Exception {
        // 1. Create Restaurant
        RestaurantRequest restaurantRequest = RestaurantRequest.builder()
                .name("Paradise Biryani House")
                .location("Secunderabad")
                .region("South")
                .address("MG Road, Secunderabad")
                .phone("9848012345")
                .rating(4.6)
                .build();

        MvcResult restResult = mockMvc.perform(post("/restaurant/create")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(restaurantRequest)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.restaurantId").exists())
                .andExpect(jsonPath("$.name").value("Paradise Biryani House"))
                .andExpect(jsonPath("$.phone").value("9848012345"))
                .andExpect(jsonPath("$.active").value(true))
                .andReturn();

        RestaurantResponse createdRestaurant = objectMapper.readValue(
                restResult.getResponse().getContentAsString(),
                RestaurantResponse.class
        );
        Long restaurantId = createdRestaurant.getRestaurantId();
        assertNotNull(restaurantId);

        // Verify persistence in H2 DB
        assertTrue(restaurantRepository.findById(restaurantId).isPresent());

        // 2. Add Menu Item to Created Restaurant
        MenuItemRequest menuRequest = MenuItemRequest.builder()
                .name("Mutton Dum Biryani")
                .description("Authentic spiced dum biryani")
                .category("Main Course")
                .price(350.0)
                .available(true)
                .build();

        MvcResult menuResult = mockMvc.perform(post("/restaurant/" + restaurantId + "/menu")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(menuRequest)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.menuItemId").exists())
                .andExpect(jsonPath("$.restaurantId").value(restaurantId))
                .andExpect(jsonPath("$.name").value("Mutton Dum Biryani"))
                .andExpect(jsonPath("$.price").value(350.0))
                .andExpect(jsonPath("$.available").value(true))
                .andReturn();

        MenuItemResponse createdMenuItem = objectMapper.readValue(
                menuResult.getResponse().getContentAsString(),
                MenuItemResponse.class
        );
        Long menuItemId = createdMenuItem.getMenuItemId();
        assertNotNull(menuItemId);

        // Verify persistence in H2 DB
        assertTrue(menuRepository.findById(menuItemId).isPresent());

        // 3. Test Authoritative Validation Endpoint (Crucial for OrderService)
        mockMvc.perform(get("/menu-item/" + menuItemId + "/validate"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.menuItemId").value(menuItemId))
                .andExpect(jsonPath("$.restaurantId").value(restaurantId))
                .andExpect(jsonPath("$.name").value("Mutton Dum Biryani"))
                .andExpect(jsonPath("$.price").value(350.0))
                .andExpect(jsonPath("$.available").value(true));

        // 4. Toggle Availability using PATCH
        AvailabilityRequest toggleRequest = new AvailabilityRequest(false);
        mockMvc.perform(patch("/menu-item/" + menuItemId + "/availability")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(toggleRequest)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.available").value(false));

        // Verify Authoritative Validation Endpoint reflects updated availability
        mockMvc.perform(get("/menu-item/" + menuItemId + "/validate"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.available").value(false));

        // 5. Query Search Endpoints
        mockMvc.perform(get("/restaurant/search").param("name", "Paradise"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(greaterThanOrEqualTo(1))))
                .andExpect(jsonPath("$[0].name").value("Paradise Biryani House"));

        mockMvc.perform(get("/menu-item/search").param("name", "Biryani"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(greaterThanOrEqualTo(1))))
                .andExpect(jsonPath("$[0].name").value("Mutton Dum Biryani"))
                .andExpect(jsonPath("$[0].restaurantName").value("Paradise Biryani House"));

        // 6. Delete Menu Item & Restaurant
        mockMvc.perform(delete("/menu-item/" + menuItemId))
                .andExpect(status().isNoContent());

        assertFalse(menuRepository.findById(menuItemId).isPresent());

        mockMvc.perform(delete("/restaurant/" + restaurantId))
                .andExpect(status().isNoContent());

        assertFalse(restaurantRepository.findById(restaurantId).isPresent());
    }

    @Test
    @DisplayName("Integration Test: Duplicate Phone Number is Rejected and Database remains Consistent")
    void testDuplicatePhoneRejectionIntegration() throws Exception {
        RestaurantRequest request1 = RestaurantRequest.builder()
                .name("Grand Hotel")
                .location("Abids")
                .region("South")
                .address("Abids Crossroads")
                .phone("9988776655")
                .rating(4.2)
                .build();

        mockMvc.perform(post("/restaurant/create")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request1)))
                .andExpect(status().isCreated());

        assertEquals(1, restaurantRepository.count());

        // Attempt duplicate phone
        RestaurantRequest request2 = RestaurantRequest.builder()
                .name("Grand Palace")
                .location("Banjara Hills")
                .region("South")
                .address("Road No 1")
                .phone("9988776655")
                .rating(4.0)
                .build();

        mockMvc.perform(post("/restaurant/create")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request2)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.message").value("Restaurant already exists with phone: 9988776655"));

        // Count should still be 1
        assertEquals(1, restaurantRepository.count());
    }
}
