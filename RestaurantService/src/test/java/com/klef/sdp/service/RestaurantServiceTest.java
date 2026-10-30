package com.klef.sdp.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.klef.sdp.dto.RestaurantRequest;
import com.klef.sdp.dto.RestaurantResponse;
import com.klef.sdp.entity.Restaurant;
import com.klef.sdp.exception.DuplicateRestaurantException;
import com.klef.sdp.exception.RestaurantNotFoundException;
import com.klef.sdp.repository.RestaurantRepository;

@ExtendWith(MockitoExtension.class)
class RestaurantServiceTest {

    @Mock
    private RestaurantRepository repository;

    private RestaurantServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new RestaurantServiceImpl(repository);
    }

    @Test
    @DisplayName("Create restaurant successfully when phone does not exist")
    void testCreateRestaurant_Success() {
        RestaurantRequest request = RestaurantRequest.builder()
                .name("Spice Symphony")
                .location("Downtown")
                .region("South")
                .address("123 Main Street")
                .phone("9876543210")
                .rating(4.5)
                .build();

        when(repository.existsByPhone("9876543210")).thenReturn(false);
        when(repository.save(any(Restaurant.class))).thenAnswer(invocation -> {
            Restaurant r = invocation.getArgument(0);
            r.setRestaurantId(1L);
            return r;
        });

        RestaurantResponse response = service.create(request);

        assertNotNull(response);
        assertEquals(1L, response.getRestaurantId());
        assertEquals("Spice Symphony", response.getName());
        assertEquals("Downtown", response.getLocation());
        assertEquals("South", response.getRegion());
        assertEquals("123 Main Street", response.getAddress());
        assertEquals("9876543210", response.getPhone());
        assertEquals(4.5, response.getRating());
        assertTrue(response.getActive());
        assertNotNull(response.getCreatedAt());
        assertNotNull(response.getUpdatedAt());

        ArgumentCaptor<Restaurant> captor = ArgumentCaptor.forClass(Restaurant.class);
        verify(repository).save(captor.capture());
        Restaurant saved = captor.getValue();
        assertEquals("Spice Symphony", saved.getName());
        assertEquals("9876543210", saved.getPhone());
    }

    @Test
    @DisplayName("Create restaurant throws DuplicateRestaurantException when phone already exists")
    void testCreateRestaurant_DuplicatePhone_ThrowsException() {
        RestaurantRequest request = RestaurantRequest.builder()
                .name("Spice Symphony")
                .location("Downtown")
                .region("South")
                .address("123 Main Street")
                .phone("9876543210")
                .rating(4.5)
                .build();

        when(repository.existsByPhone("9876543210")).thenReturn(true);

        DuplicateRestaurantException ex = assertThrows(
                DuplicateRestaurantException.class,
                () -> service.create(request)
        );

        assertTrue(ex.getMessage().contains("9876543210"));
        verify(repository, never()).save(any(Restaurant.class));
    }

    @Test
    @DisplayName("Retrieve restaurant by existing ID returns correct details")
    void testGetById_Success() {
        Restaurant restaurant = createSampleRestaurant(1L, "9876543210");
        when(repository.findById(1L)).thenReturn(Optional.of(restaurant));

        RestaurantResponse response = service.getById(1L);

        assertNotNull(response);
        assertEquals(1L, response.getRestaurantId());
        assertEquals("Spice Symphony", response.getName());
        assertEquals("Downtown", response.getLocation());
        assertEquals("9876543210", response.getPhone());
    }

    @Test
    @DisplayName("Retrieve restaurant by non-existent ID throws RestaurantNotFoundException")
    void testGetById_NotFound_ThrowsException() {
        when(repository.findById(999L)).thenReturn(Optional.empty());

        RestaurantNotFoundException ex = assertThrows(
                RestaurantNotFoundException.class,
                () -> service.getById(999L)
        );

        assertTrue(ex.getMessage().contains("999"));
    }

    @Test
    @DisplayName("Retrieve all restaurants returns full list")
    void testGetAll_Success() {
        Restaurant r1 = createSampleRestaurant(1L, "9876543210");
        Restaurant r2 = createSampleRestaurant(2L, "9876543211");
        r2.setName("Urban Bites");

        when(repository.findAll()).thenReturn(List.of(r1, r2));

        List<RestaurantResponse> list = service.getAll();

        assertNotNull(list);
        assertEquals(2, list.size());
        assertEquals("Spice Symphony", list.get(0).getName());
        assertEquals("Urban Bites", list.get(1).getName());
    }

    @Test
    @DisplayName("Update existing restaurant succeeds with valid data")
    void testUpdateRestaurant_Success() {
        Restaurant existing = createSampleRestaurant(1L, "9876543210");
        when(repository.findById(1L)).thenReturn(Optional.of(existing));
        when(repository.save(any(Restaurant.class))).thenAnswer(invocation -> invocation.getArgument(0));

        RestaurantRequest updateRequest = RestaurantRequest.builder()
                .name("Spice Symphony Elite")
                .location("Uptown")
                .region("North")
                .address("456 Grand Ave")
                .phone("9876543210") // Same phone
                .rating(4.8)
                .build();

        RestaurantResponse response = service.update(1L, updateRequest);

        assertNotNull(response);
        assertEquals("Spice Symphony Elite", response.getName());
        assertEquals("Uptown", response.getLocation());
        assertEquals("North", response.getRegion());
        assertEquals("456 Grand Ave", response.getAddress());
        assertEquals(4.8, response.getRating());
        verify(repository).save(existing);
    }

    @Test
    @DisplayName("Update restaurant throws RestaurantNotFoundException when ID does not exist")
    void testUpdateRestaurant_NotFound_ThrowsException() {
        when(repository.findById(999L)).thenReturn(Optional.empty());

        RestaurantRequest updateRequest = RestaurantRequest.builder()
                .name("Spice Symphony Elite")
                .location("Uptown")
                .region("North")
                .address("456 Grand Ave")
                .phone("9876543210")
                .rating(4.8)
                .build();

        assertThrows(
                RestaurantNotFoundException.class,
                () -> service.update(999L, updateRequest)
        );
        verify(repository, never()).save(any(Restaurant.class));
    }

    @Test
    @DisplayName("Update restaurant throws DuplicateRestaurantException when changed phone belongs to another restaurant")
    void testUpdateRestaurant_DuplicatePhone_ThrowsException() {
        Restaurant existing = createSampleRestaurant(1L, "9876543210");
        when(repository.findById(1L)).thenReturn(Optional.of(existing));
        when(repository.existsByPhone("9999999999")).thenReturn(true);

        RestaurantRequest updateRequest = RestaurantRequest.builder()
                .name("Spice Symphony Elite")
                .location("Uptown")
                .region("North")
                .address("456 Grand Ave")
                .phone("9999999999") // New phone that is already taken
                .rating(4.8)
                .build();

        DuplicateRestaurantException ex = assertThrows(
                DuplicateRestaurantException.class,
                () -> service.update(1L, updateRequest)
        );

        assertTrue(ex.getMessage().contains("9999999999"));
        verify(repository, never()).save(existing);
    }

    @Test
    @DisplayName("Delete restaurant successfully deletes entity when found")
    void testDeleteRestaurant_Success() {
        Restaurant existing = createSampleRestaurant(1L, "9876543210");
        when(repository.findById(1L)).thenReturn(Optional.of(existing));

        service.delete(1L);

        verify(repository).delete(existing);
    }

    @Test
    @DisplayName("Delete restaurant throws RestaurantNotFoundException when ID does not exist")
    void testDeleteRestaurant_NotFound_ThrowsException() {
        when(repository.findById(999L)).thenReturn(Optional.empty());

        assertThrows(
                RestaurantNotFoundException.class,
                () -> service.delete(999L)
        );
        verify(repository, never()).delete(any(Restaurant.class));
    }

    @Test
    @DisplayName("Search restaurants by name returns matching list")
    void testSearchByName_Success() {
        Restaurant r1 = createSampleRestaurant(1L, "9876543210");
        when(repository.findByNameContainingIgnoreCase("spice")).thenReturn(List.of(r1));

        List<RestaurantResponse> results = service.searchByName("spice");

        assertEquals(1, results.size());
        assertEquals("Spice Symphony", results.get(0).getName());
    }

    @Test
    @DisplayName("Search restaurants by location returns matching list")
    void testSearchByLocation_Success() {
        Restaurant r1 = createSampleRestaurant(1L, "9876543210");
        when(repository.findByLocationContainingIgnoreCase("down")).thenReturn(List.of(r1));

        List<RestaurantResponse> results = service.searchByLocation("down");

        assertEquals(1, results.size());
        assertEquals("Downtown", results.get(0).getLocation());
    }

    private Restaurant createSampleRestaurant(Long id, String phone) {
        return Restaurant.builder()
                .restaurantId(id)
                .name("Spice Symphony")
                .location("Downtown")
                .region("South")
                .address("123 Main Street")
                .phone(phone)
                .rating(4.5)
                .active(true)
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();
    }
}

