package com.klef.sdp.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
import com.klef.sdp.dto.RestaurantRequest;
import com.klef.sdp.dto.RestaurantResponse;
import com.klef.sdp.exception.DuplicateRestaurantException;
import com.klef.sdp.exception.GlobalExceptionHandler;
import com.klef.sdp.exception.RestaurantNotFoundException;
import com.klef.sdp.security.JwtUtil;
import com.klef.sdp.service.RestaurantService;

@WebMvcTest(RestaurantController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import(GlobalExceptionHandler.class)
class RestaurantControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private RestaurantService service;

    @MockitoBean
    private JwtUtil jwtUtil;

    @Test
    @DisplayName("POST /restaurant/create returns 201 Created on valid input")
    void testCreateRestaurant_Success() throws Exception {
        RestaurantRequest request = RestaurantRequest.builder()
                .name("Flavors of India")
                .location("Central Square")
                .region("North")
                .address("100 Food Court")
                .phone("9876543210")
                .rating(4.5)
                .build();

        RestaurantResponse response = RestaurantResponse.builder()
                .restaurantId(1L)
                .name("Flavors of India")
                .location("Central Square")
                .region("North")
                .address("100 Food Court")
                .phone("9876543210")
                .rating(4.5)
                .active(true)
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();

        when(service.create(any(RestaurantRequest.class))).thenReturn(response);

        mockMvc.perform(post("/restaurant/create")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.restaurantId").value(1L))
                .andExpect(jsonPath("$.name").value("Flavors of India"))
                .andExpect(jsonPath("$.phone").value("9876543210"))
                .andExpect(jsonPath("$.active").value(true));
    }

    @Test
    @DisplayName("POST /restaurant/create returns 400 Bad Request on invalid phone format")
    void testCreateRestaurant_InvalidPhone_Returns400() throws Exception {
        RestaurantRequest request = RestaurantRequest.builder()
                .name("Flavors of India")
                .location("Central Square")
                .region("North")
                .address("100 Food Court")
                .phone("12345") // Invalid phone
                .rating(4.5)
                .build();

        mockMvc.perform(post("/restaurant/create")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").exists());
    }

    @Test
    @DisplayName("POST /restaurant/create returns 409 Conflict on duplicate restaurant phone")
    void testCreateRestaurant_DuplicatePhone_Returns409() throws Exception {
        RestaurantRequest request = RestaurantRequest.builder()
                .name("Flavors of India")
                .location("Central Square")
                .region("North")
                .address("100 Food Court")
                .phone("9876543210")
                .rating(4.5)
                .build();

        when(service.create(any(RestaurantRequest.class)))
                .thenThrow(new DuplicateRestaurantException("Restaurant already exists with phone: 9876543210"));

        mockMvc.perform(post("/restaurant/create")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.message").value("Restaurant already exists with phone: 9876543210"));
    }

    @Test
    @DisplayName("GET /restaurant/all returns 200 OK and list of restaurants")
    void testGetAllRestaurants_Returns200() throws Exception {
        RestaurantResponse r1 = RestaurantResponse.builder()
                .restaurantId(1L)
                .name("Flavors of India")
                .location("Central Square")
                .region("North")
                .address("100 Food Court")
                .phone("9876543210")
                .rating(4.5)
                .active(true)
                .build();

        when(service.getAll()).thenReturn(List.of(r1));

        mockMvc.perform(get("/restaurant/all"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].restaurantId").value(1L))
                .andExpect(jsonPath("$[0].name").value("Flavors of India"));
    }

    @Test
    @DisplayName("GET /restaurant/{restaurantId} returns 200 OK when found")
    void testGetRestaurantById_Success() throws Exception {
        RestaurantResponse r1 = RestaurantResponse.builder()
                .restaurantId(1L)
                .name("Flavors of India")
                .location("Central Square")
                .region("North")
                .address("100 Food Court")
                .phone("9876543210")
                .rating(4.5)
                .active(true)
                .build();

        when(service.getById(1L)).thenReturn(r1);

        mockMvc.perform(get("/restaurant/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.restaurantId").value(1L))
                .andExpect(jsonPath("$.name").value("Flavors of India"));
    }

    @Test
    @DisplayName("GET /restaurant/{restaurantId} returns 404 Not Found when not found")
    void testGetRestaurantById_NotFound_Returns404() throws Exception {
        when(service.getById(999L))
                .thenThrow(new RestaurantNotFoundException("Restaurant not found with id: 999"));

        mockMvc.perform(get("/restaurant/999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.message").value("Restaurant not found with id: 999"));
    }

    @Test
    @DisplayName("GET /restaurant/search?name= returns 200 OK and matches")
    void testSearchByName_Returns200() throws Exception {
        RestaurantResponse r1 = RestaurantResponse.builder()
                .restaurantId(1L)
                .name("Flavors of India")
                .build();

        when(service.searchByName("flavors")).thenReturn(List.of(r1));

        mockMvc.perform(get("/restaurant/search").param("name", "flavors"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Flavors of India"));
    }

    @Test
    @DisplayName("GET /restaurant/location?location= returns 200 OK and matches")
    void testSearchByLocation_Returns200() throws Exception {
        RestaurantResponse r1 = RestaurantResponse.builder()
                .restaurantId(1L)
                .name("Flavors of India")
                .location("Central Square")
                .build();

        when(service.searchByLocation("central")).thenReturn(List.of(r1));

        mockMvc.perform(get("/restaurant/location").param("location", "central"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].location").value("Central Square"));
    }

    @Test
    @DisplayName("PUT /restaurant/{restaurantId} returns 200 OK on valid update")
    void testUpdateRestaurant_Success() throws Exception {
        RestaurantRequest request = RestaurantRequest.builder()
                .name("Flavors of India Express")
                .location("Central Square")
                .region("North")
                .address("100 Food Court")
                .phone("9876543210")
                .rating(4.7)
                .build();

        RestaurantResponse response = RestaurantResponse.builder()
                .restaurantId(1L)
                .name("Flavors of India Express")
                .location("Central Square")
                .region("North")
                .address("100 Food Court")
                .phone("9876543210")
                .rating(4.7)
                .active(true)
                .build();

        when(service.update(eq(1L), any(RestaurantRequest.class))).thenReturn(response);

        mockMvc.perform(put("/restaurant/1")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Flavors of India Express"))
                .andExpect(jsonPath("$.rating").value(4.7));
    }

    @Test
    @DisplayName("PUT /restaurant/{restaurantId} returns 404 Not Found when ID does not exist")
    void testUpdateRestaurant_NotFound_Returns404() throws Exception {
        RestaurantRequest request = RestaurantRequest.builder()
                .name("Flavors of India Express")
                .location("Central Square")
                .region("North")
                .address("100 Food Court")
                .phone("9876543210")
                .rating(4.7)
                .build();

        when(service.update(eq(999L), any(RestaurantRequest.class)))
                .thenThrow(new RestaurantNotFoundException("Restaurant not found with id: 999"));

        mockMvc.perform(put("/restaurant/999")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    @DisplayName("DELETE /restaurant/{restaurantId} returns 204 No Content on success")
    void testDeleteRestaurant_Success() throws Exception {
        doNothing().when(service).delete(1L);

        mockMvc.perform(delete("/restaurant/1"))
                .andExpect(status().isNoContent());
    }

    @Test
    @DisplayName("DELETE /restaurant/{restaurantId} returns 404 Not Found when ID does not exist")
    void testDeleteRestaurant_NotFound_Returns404() throws Exception {
        doThrow(new RestaurantNotFoundException("Restaurant not found with id: 999"))
                .when(service).delete(999L);

        mockMvc.perform(delete("/restaurant/999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }
}
