package com.klef.sdp.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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

import com.klef.sdp.dto.AvailabilityRequest;
import com.klef.sdp.dto.MenuItemRequest;
import com.klef.sdp.dto.MenuItemResponse;
import com.klef.sdp.dto.MenuItemSearchResponse;
import com.klef.sdp.dto.MenuItemValidationResponse;
import com.klef.sdp.entity.MenuItem;
import com.klef.sdp.entity.Restaurant;
import com.klef.sdp.exception.MenuItemNotFoundException;
import com.klef.sdp.exception.RestaurantNotFoundException;
import com.klef.sdp.repository.MenuRepository;
import com.klef.sdp.repository.RestaurantRepository;

@ExtendWith(MockitoExtension.class)
class MenuServiceTest {

    @Mock
    private MenuRepository menuRepo;

    @Mock
    private RestaurantRepository restaurantRepo;

    private MenuServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new MenuServiceImpl(menuRepo, restaurantRepo);
    }

    @Test
    @DisplayName("Create menu item successfully when restaurant exists")
    void testCreateMenuItem_Success() {
        Restaurant restaurant = createSampleRestaurant(1L);
        when(restaurantRepo.findById(1L)).thenReturn(Optional.of(restaurant));

        MenuItemRequest request = MenuItemRequest.builder()
                .name("Butter Chicken")
                .description("Rich curry")
                .category("Main Course")
                .price(280.0)
                .available(true)
                .build();

        when(menuRepo.save(any(MenuItem.class))).thenAnswer(invocation -> {
            MenuItem m = invocation.getArgument(0);
            m.setMenuItemId(10L);
            return m;
        });

        MenuItemResponse response = service.create(1L, request);

        assertNotNull(response);
        assertEquals(10L, response.getMenuItemId());
        assertEquals(1L, response.getRestaurantId());
        assertEquals("Butter Chicken", response.getName());
        assertEquals("Rich curry", response.getDescription());
        assertEquals("Main Course", response.getCategory());
        assertEquals(280.0, response.getPrice());
        assertTrue(response.getAvailable());
        assertNotNull(response.getCreatedAt());
        assertNotNull(response.getUpdatedAt());

        ArgumentCaptor<MenuItem> captor = ArgumentCaptor.forClass(MenuItem.class);
        verify(menuRepo).save(captor.capture());
        assertEquals("Butter Chicken", captor.getValue().getName());
        assertEquals(restaurant, captor.getValue().getRestaurant());
    }

    @Test
    @DisplayName("Create menu item throws RestaurantNotFoundException when restaurant does not exist")
    void testCreateMenuItem_RestaurantNotFound_ThrowsException() {
        when(restaurantRepo.findById(999L)).thenReturn(Optional.empty());

        MenuItemRequest request = MenuItemRequest.builder()
                .name("Butter Chicken")
                .category("Main Course")
                .price(280.0)
                .build();

        assertThrows(
                RestaurantNotFoundException.class,
                () -> service.create(999L, request)
        );
        verify(menuRepo, never()).save(any(MenuItem.class));
    }

    @Test
    @DisplayName("Get menu items by restaurant returns all items for existing restaurant")
    void testGetByRestaurant_Success() {
        Restaurant restaurant = createSampleRestaurant(1L);
        when(restaurantRepo.existsById(1L)).thenReturn(true);

        MenuItem item1 = createSampleMenuItem(10L, restaurant, "Paneer Tikka", 220.0, true);
        MenuItem item2 = createSampleMenuItem(11L, restaurant, "Garlic Naan", 60.0, true);

        when(menuRepo.findByRestaurantRestaurantId(1L)).thenReturn(List.of(item1, item2));

        List<MenuItemResponse> result = service.getByRestaurant(1L);

        assertNotNull(result);
        assertEquals(2, result.size());
        assertEquals("Paneer Tikka", result.get(0).getName());
        assertEquals("Garlic Naan", result.get(1).getName());
    }

    @Test
    @DisplayName("Get menu items by restaurant throws RestaurantNotFoundException when restaurant does not exist")
    void testGetByRestaurant_RestaurantNotFound_ThrowsException() {
        when(restaurantRepo.existsById(999L)).thenReturn(false);

        assertThrows(
                RestaurantNotFoundException.class,
                () -> service.getByRestaurant(999L)
        );
        verify(menuRepo, never()).findByRestaurantRestaurantId(any());
    }

    @Test
    @DisplayName("Get menu item by ID returns item response when found")
    void testGetById_Success() {
        Restaurant restaurant = createSampleRestaurant(1L);
        MenuItem item = createSampleMenuItem(10L, restaurant, "Biryani", 350.0, true);
        when(menuRepo.findById(10L)).thenReturn(Optional.of(item));

        MenuItemResponse response = service.getById(10L);

        assertNotNull(response);
        assertEquals(10L, response.getMenuItemId());
        assertEquals(1L, response.getRestaurantId());
        assertEquals("Biryani", response.getName());
        assertEquals(350.0, response.getPrice());
    }

    @Test
    @DisplayName("Get menu item by non-existent ID throws MenuItemNotFoundException")
    void testGetById_NotFound_ThrowsException() {
        when(menuRepo.findById(999L)).thenReturn(Optional.empty());

        assertThrows(
                MenuItemNotFoundException.class,
                () -> service.getById(999L)
        );
    }

    @Test
    @DisplayName("Update menu item succeeds with updated fields")
    void testUpdateMenuItem_Success() {
        Restaurant restaurant = createSampleRestaurant(1L);
        MenuItem item = createSampleMenuItem(10L, restaurant, "Biryani", 350.0, true);
        when(menuRepo.findById(10L)).thenReturn(Optional.of(item));
        when(menuRepo.save(any(MenuItem.class))).thenAnswer(invocation -> invocation.getArgument(0));

        MenuItemRequest updateRequest = MenuItemRequest.builder()
                .name("Special Dum Biryani")
                .description("Authentic dum biryani")
                .category("Biryani")
                .price(380.0)
                .available(true)
                .build();

        MenuItemResponse response = service.update(10L, updateRequest);

        assertNotNull(response);
        assertEquals("Special Dum Biryani", response.getName());
        assertEquals("Authentic dum biryani", response.getDescription());
        assertEquals(380.0, response.getPrice());
        verify(menuRepo).save(item);
    }

    @Test
    @DisplayName("Update menu item throws MenuItemNotFoundException when item does not exist")
    void testUpdateMenuItem_NotFound_ThrowsException() {
        when(menuRepo.findById(999L)).thenReturn(Optional.empty());

        MenuItemRequest updateRequest = MenuItemRequest.builder()
                .name("Biryani")
                .price(300.0)
                .build();

        assertThrows(
                MenuItemNotFoundException.class,
                () -> service.update(999L, updateRequest)
        );
        verify(menuRepo, never()).save(any(MenuItem.class));
    }

    @Test
    @DisplayName("Validate menu item returns exact authorative response required by OrderService")
    void testValidateMenuItem_Success() {
        Restaurant restaurant = createSampleRestaurant(2L);
        MenuItem item = createSampleMenuItem(15L, restaurant, "Veg Thali", 180.0, true);
        when(menuRepo.findById(15L)).thenReturn(Optional.of(item));

        MenuItemValidationResponse validation = service.validateMenuItem(15L);

        assertNotNull(validation);
        assertEquals(15L, validation.getMenuItemId());
        assertEquals(2L, validation.getRestaurantId());
        assertEquals("Veg Thali", validation.getName());
        assertEquals(180.0, validation.getPrice());
        assertTrue(validation.getAvailable());
    }

    @Test
    @DisplayName("Validate unavailable menu item returns available false")
    void testValidateMenuItem_UnavailableItem() {
        Restaurant restaurant = createSampleRestaurant(2L);
        MenuItem item = createSampleMenuItem(15L, restaurant, "Veg Thali", 180.0, false);
        when(menuRepo.findById(15L)).thenReturn(Optional.of(item));

        MenuItemValidationResponse validation = service.validateMenuItem(15L);

        assertNotNull(validation);
        assertFalse(validation.getAvailable());
        assertEquals(180.0, validation.getPrice());
    }

    @Test
    @DisplayName("Validate nonexistent menu item throws MenuItemNotFoundException")
    void testValidateMenuItem_NotFound_ThrowsException() {
        when(menuRepo.findById(999L)).thenReturn(Optional.empty());

        assertThrows(
                MenuItemNotFoundException.class,
                () -> service.validateMenuItem(999L)
        );
    }

    @Test
    @DisplayName("Delete menu item deletes entity when found")
    void testDeleteMenuItem_Success() {
        Restaurant restaurant = createSampleRestaurant(1L);
        MenuItem item = createSampleMenuItem(10L, restaurant, "Salad", 90.0, true);
        when(menuRepo.findById(10L)).thenReturn(Optional.of(item));

        service.delete(10L);

        verify(menuRepo).delete(item);
    }

    @Test
    @DisplayName("Delete menu item throws MenuItemNotFoundException when not found")
    void testDeleteMenuItem_NotFound_ThrowsException() {
        when(menuRepo.findById(999L)).thenReturn(Optional.empty());

        assertThrows(
                MenuItemNotFoundException.class,
                () -> service.delete(999L)
        );
        verify(menuRepo, never()).delete(any(MenuItem.class));
    }

    @Test
    @DisplayName("Search food returns list of matching items across restaurants")
    void testSearchFood_Success() {
        Restaurant restaurant = createSampleRestaurant(1L);
        MenuItem item = createSampleMenuItem(10L, restaurant, "Chicken Kebab", 250.0, true);
        when(menuRepo.findByNameContainingIgnoreCase("kebab")).thenReturn(List.of(item));

        List<MenuItemSearchResponse> results = service.searchFood("kebab");

        assertNotNull(results);
        assertEquals(1, results.size());
        assertEquals("Chicken Kebab", results.get(0).getName());
        assertEquals("Spice Symphony", results.get(0).getRestaurantName());
        assertEquals("Downtown", results.get(0).getLocation());
        assertEquals(250.0, results.get(0).getPrice());
    }

    @Test
    @DisplayName("Update availability status changes item available flag")
    void testUpdateAvailability_Success() {
        Restaurant restaurant = createSampleRestaurant(1L);
        MenuItem item = createSampleMenuItem(10L, restaurant, "Pasta", 210.0, true);
        when(menuRepo.findById(10L)).thenReturn(Optional.of(item));
        when(menuRepo.save(any(MenuItem.class))).thenAnswer(invocation -> invocation.getArgument(0));

        AvailabilityRequest request = new AvailabilityRequest(false);
        MenuItemResponse response = service.updateAvailability(10L, request);

        assertNotNull(response);
        assertFalse(response.getAvailable());
        verify(menuRepo).save(item);
    }

    @Test
    @DisplayName("Update availability throws MenuItemNotFoundException when item does not exist")
    void testUpdateAvailability_NotFound_ThrowsException() {
        when(menuRepo.findById(999L)).thenReturn(Optional.empty());

        AvailabilityRequest request = new AvailabilityRequest(true);

        assertThrows(
                MenuItemNotFoundException.class,
                () -> service.updateAvailability(999L, request)
        );
        verify(menuRepo, never()).save(any(MenuItem.class));
    }

    private Restaurant createSampleRestaurant(Long id) {
        return Restaurant.builder()
                .restaurantId(id)
                .name("Spice Symphony")
                .location("Downtown")
                .region("South")
                .address("123 Main Street")
                .phone("9876543210")
                .rating(4.5)
                .active(true)
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();
    }

    private MenuItem createSampleMenuItem(Long id, Restaurant restaurant, String name, Double price, Boolean available) {
        return MenuItem.builder()
                .menuItemId(id)
                .restaurant(restaurant)
                .name(name)
                .description("Delicious food item")
                .category("Main Course")
                .price(price)
                .available(available)
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .build();
    }
}

