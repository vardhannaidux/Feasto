package com.klef.sdp.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.klef.sdp.dto.AvailabilityRequest;
import com.klef.sdp.dto.MenuItemRequest;
import com.klef.sdp.dto.MenuItemResponse;
import com.klef.sdp.dto.MenuItemSearchResponse;
import com.klef.sdp.dto.MenuItemValidationResponse;
import com.klef.sdp.exception.GlobalExceptionHandler;
import com.klef.sdp.exception.MenuItemNotFoundException;
import com.klef.sdp.exception.RestaurantNotFoundException;
import com.klef.sdp.security.JwtUtil;
import com.klef.sdp.service.MenuService;

@WebMvcTest(MenuController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import(GlobalExceptionHandler.class)
class MenuControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private MenuService service;

    @MockitoBean
    private JwtUtil jwtUtil;

    @Test
    @DisplayName("POST /restaurant/{restaurantId}/menu returns 201 Created on valid input")
    void testCreateMenuItem_Success() throws Exception {
        MenuItemRequest request = MenuItemRequest.builder()
                .name("Paneer Butter Masala")
                .description("Rich cottage cheese curry")
                .category("Main Course")
                .price(260.0)
                .available(true)
                .build();

        MenuItemResponse response = MenuItemResponse.builder()
                .menuItemId(10L)
                .restaurantId(1L)
                .name("Paneer Butter Masala")
                .description("Rich cottage cheese curry")
                .category("Main Course")
                .price(260.0)
                .available(true)
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();

        when(service.create(eq(1L), any(MenuItemRequest.class))).thenReturn(response);

        mockMvc.perform(post("/restaurant/1/menu")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.menuItemId").value(10L))
                .andExpect(jsonPath("$.restaurantId").value(1L))
                .andExpect(jsonPath("$.name").value("Paneer Butter Masala"))
                .andExpect(jsonPath("$.price").value(260.0))
                .andExpect(jsonPath("$.available").value(true));
    }

    @Test
    @DisplayName("POST /restaurant/{restaurantId}/menu returns 400 Bad Request on invalid price (<= 0)")
    void testCreateMenuItem_InvalidPrice_Returns400() throws Exception {
        MenuItemRequest request = MenuItemRequest.builder()
                .name("Paneer Butter Masala")
                .category("Main Course")
                .price(0.0) // Invalid: price must be >= 0.01
                .available(true)
                .build();

        mockMvc.perform(post("/restaurant/1/menu")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").exists());
    }

    @Test
    @DisplayName("POST /restaurant/{restaurantId}/menu returns 404 Not Found when restaurant does not exist")
    void testCreateMenuItem_RestaurantNotFound_Returns404() throws Exception {
        MenuItemRequest request = MenuItemRequest.builder()
                .name("Paneer Butter Masala")
                .category("Main Course")
                .price(260.0)
                .available(true)
                .build();

        when(service.create(eq(999L), any(MenuItemRequest.class)))
                .thenThrow(new RestaurantNotFoundException("Restaurant not found with id: 999"));

        mockMvc.perform(post("/restaurant/999/menu")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    @DisplayName("GET /restaurant/{restaurantId}/menu returns 200 OK and menu items")
    void testGetMenu_Success() throws Exception {
        MenuItemResponse item = MenuItemResponse.builder()
                .menuItemId(10L)
                .restaurantId(1L)
                .name("Paneer Butter Masala")
                .price(260.0)
                .available(true)
                .build();

        when(service.getByRestaurant(1L)).thenReturn(List.of(item));

        mockMvc.perform(get("/restaurant/1/menu"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].menuItemId").value(10L))
                .andExpect(jsonPath("$[0].name").value("Paneer Butter Masala"));
    }

    @Test
    @DisplayName("GET /restaurant/{restaurantId}/menu returns 404 Not Found when restaurant does not exist")
    void testGetMenu_RestaurantNotFound_Returns404() throws Exception {
        when(service.getByRestaurant(999L))
                .thenThrow(new RestaurantNotFoundException("Restaurant not found with id: 999"));

        mockMvc.perform(get("/restaurant/999/menu"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    @DisplayName("GET /menu-item/{menuItemId} returns 200 OK when menu item exists")
    void testGetById_Success() throws Exception {
        MenuItemResponse item = MenuItemResponse.builder()
                .menuItemId(10L)
                .restaurantId(1L)
                .name("Paneer Butter Masala")
                .price(260.0)
                .available(true)
                .build();

        when(service.getById(10L)).thenReturn(item);

        mockMvc.perform(get("/menu-item/10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.menuItemId").value(10L))
                .andExpect(jsonPath("$.name").value("Paneer Butter Masala"));
    }

    @Test
    @DisplayName("GET /menu-item/{menuItemId} returns 404 Not Found when item does not exist")
    void testGetById_NotFound_Returns404() throws Exception {
        when(service.getById(999L))
                .thenThrow(new MenuItemNotFoundException("Menu item not found with id: 999"));

        mockMvc.perform(get("/menu-item/999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    @DisplayName("GET /menu-item/{menuItemId}/validate returns exact JSON contract required by OrderService")
    void testValidateMenuItem_Success() throws Exception {
        MenuItemValidationResponse validation = MenuItemValidationResponse.builder()
                .menuItemId(10L)
                .restaurantId(2L)
                .name("Chicken Biryani")
                .price(250.0)
                .available(true)
                .build();

        when(service.validateMenuItem(10L)).thenReturn(validation);

        mockMvc.perform(get("/menu-item/10/validate"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.menuItemId").value(10L))
                .andExpect(jsonPath("$.restaurantId").value(2L))
                .andExpect(jsonPath("$.name").value("Chicken Biryani"))
                .andExpect(jsonPath("$.price").value(250.0))
                .andExpect(jsonPath("$.available").value(true));
    }

    @Test
    @DisplayName("GET /menu-item/{menuItemId}/validate returns 404 Not Found when item does not exist")
    void testValidateMenuItem_NotFound_Returns404() throws Exception {
        when(service.validateMenuItem(999L))
                .thenThrow(new MenuItemNotFoundException("Menu item not found with id: 999"));

        mockMvc.perform(get("/menu-item/999/validate"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    @DisplayName("GET /menu-item/search?name= returns 200 OK and food search results")
    void testSearchFood_Success() throws Exception {
        MenuItemSearchResponse searchRes = MenuItemSearchResponse.builder()
                .menuItemId(10L)
                .restaurantId(1L)
                .restaurantName("Spice Symphony")
                .location("Downtown")
                .name("Chicken Kebab")
                .category("Starters")
                .price(240.0)
                .available(true)
                .build();

        when(service.searchFood("kebab")).thenReturn(List.of(searchRes));

        mockMvc.perform(get("/menu-item/search").param("name", "kebab"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].menuItemId").value(10L))
                .andExpect(jsonPath("$[0].restaurantName").value("Spice Symphony"))
                .andExpect(jsonPath("$[0].name").value("Chicken Kebab"));
    }

    @Test
    @DisplayName("PUT /menu-item/{menuItemId} returns 200 OK on valid update")
    void testUpdateMenuItem_Success() throws Exception {
        MenuItemRequest request = MenuItemRequest.builder()
                .name("Paneer Butter Masala Special")
                .category("Main Course")
                .price(280.0)
                .available(true)
                .build();

        MenuItemResponse response = MenuItemResponse.builder()
                .menuItemId(10L)
                .restaurantId(1L)
                .name("Paneer Butter Masala Special")
                .price(280.0)
                .available(true)
                .build();

        when(service.update(eq(10L), any(MenuItemRequest.class))).thenReturn(response);

        mockMvc.perform(put("/menu-item/10")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Paneer Butter Masala Special"))
                .andExpect(jsonPath("$.price").value(280.0));
    }

    @Test
    @DisplayName("PUT /menu-item/{menuItemId} returns 404 Not Found when item does not exist")
    void testUpdateMenuItem_NotFound_Returns404() throws Exception {
        MenuItemRequest request = MenuItemRequest.builder()
                .name("Biryani")
                .category("Main Course")
                .price(280.0)
                .build();

        when(service.update(eq(999L), any(MenuItemRequest.class)))
                .thenThrow(new MenuItemNotFoundException("Menu item not found with id: 999"));

        mockMvc.perform(put("/menu-item/999")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    @DisplayName("PATCH /menu-item/{menuItemId}/availability returns 200 OK on valid update")
    void testUpdateAvailability_Success() throws Exception {
        AvailabilityRequest request = new AvailabilityRequest(false);
        MenuItemResponse response = MenuItemResponse.builder()
                .menuItemId(10L)
                .restaurantId(1L)
                .name("Pasta")
                .price(210.0)
                .available(false)
                .build();

        when(service.updateAvailability(eq(10L), any(AvailabilityRequest.class))).thenReturn(response);

        mockMvc.perform(patch("/menu-item/10/availability")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.available").value(false));
    }

    @Test
    @DisplayName("PATCH /menu-item/{menuItemId}/availability returns 400 Bad Request when availability boolean is null")
    void testUpdateAvailability_NullAvailable_Returns400() throws Exception {
        AvailabilityRequest request = new AvailabilityRequest(null);

        mockMvc.perform(patch("/menu-item/10/availability")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    @DisplayName("DELETE /menu-item/{menuItemId} returns 204 No Content on success")
    void testDeleteMenuItem_Success() throws Exception {
        doNothing().when(service).delete(10L);

        mockMvc.perform(delete("/menu-item/10"))
                .andExpect(status().isNoContent());
    }

    @Test
    @DisplayName("DELETE /menu-item/{menuItemId} returns 404 Not Found when item does not exist")
    void testDeleteMenuItem_NotFound_Returns404() throws Exception {
        doThrow(new MenuItemNotFoundException("Menu item not found with id: 999"))
                .when(service).delete(999L);

        mockMvc.perform(delete("/menu-item/999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }
}
