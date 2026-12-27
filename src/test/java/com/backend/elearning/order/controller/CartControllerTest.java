package com.backend.elearning.order.controller;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.backend.elearning.common.security.JWTUtil;
import com.backend.elearning.common.security.TokenSessions;
import com.backend.elearning.course.model.CourseListGetVM;
import com.backend.elearning.order.model.CartListGetVM;
import com.backend.elearning.order.model.ECartAvailability;
import com.backend.elearning.order.service.CartService;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.security.autoconfigure.SecurityAutoConfiguration;
import org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@AutoConfigureMockMvc(addFilters = false)
@WebMvcTest(
        controllers = CartController.class,
        excludeAutoConfiguration = {UserDetailsServiceAutoConfiguration.class, SecurityAutoConfiguration.class})
public class CartControllerTest {
    @MockitoBean
    private JWTUtil jwtUtil;

    @MockitoBean
    private UserDetailsService userDetailsService;

    @MockitoBean
    private TokenSessions tokenSessions;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CartService cartService;

    @Test
    void addToCart_ShouldReturnCartListGetVM_WhenCourseIsAddedToCart() throws Exception {
        // Given
        Long courseId = 1L;
        CourseListGetVM courseListGetVM = new CourseListGetVM(
                1L,
                "Course Title",
                "Course Headline",
                "Beginner",
                "course-slug",
                "10h 30m",
                25,
                4.5,
                100,
                "image-url",
                1999L,
                1999L,
                false,
                "Author Name");
        CartListGetVM cartListGetVM = new CartListGetVM(1L, courseListGetVM, false, ECartAvailability.AVAILABLE);
        when(cartService.addCourseToCart(courseId)).thenReturn(cartListGetVM);
        // When & Then
        mockMvc.perform(post("/api/v1/carts/add-to-cart/course/{courseId}", courseId)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.data.id").value(cartListGetVM.id()))
                .andExpect(jsonPath("$.data.course.id")
                        .value(cartListGetVM.course().id()))
                .andExpect(jsonPath("$.data.buy_later").value(cartListGetVM.buyLater()));
    }

    @Test
    void listCartForCustomer_ShouldReturnListOfCartListGetVM() throws Exception {
        // Given
        CourseListGetVM course1 = new CourseListGetVM(
                1L,
                "Course Title 1",
                "Course Headline 1",
                "Beginner",
                "course-slug-1",
                "10h 30m",
                25,
                4.5,
                100,
                "image-url-1",
                1999L,
                1999L,
                false,
                "Author Name 1");
        CourseListGetVM course2 = new CourseListGetVM(
                2L,
                "Course Title 2",
                "Course Headline 2",
                "Intermediate",
                "course-slug-2",
                "8h 15m",
                20,
                4.2,
                80,
                "image-url-2",
                2999L,
                1999L,
                false,
                "Author Name 2");
        List<CartListGetVM> cartList = List.of(
                new CartListGetVM(1L, course1, false, ECartAvailability.AVAILABLE),
                new CartListGetVM(2L, course2, true, ECartAvailability.OWNED));
        when(cartService.listCartForUser()).thenReturn(cartList);

        // When & Then
        mockMvc.perform(get("/api/v1/carts").contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.data.size()").value(cartList.size()))
                .andExpect(jsonPath("$.data[0].id").value(cartList.get(0).id()))
                .andExpect(jsonPath("$.data[0].course.id")
                        .value(cartList.get(0).course().id()))
                .andExpect(jsonPath("$.data[0].buy_later").value(cartList.get(0).buyLater()))
                .andExpect(jsonPath("$.data[1].id").value(cartList.get(1).id()))
                .andExpect(jsonPath("$.data[1].course.id")
                        .value(cartList.get(1).course().id()))
                .andExpect(jsonPath("$.data[1].buy_later").value(cartList.get(1).buyLater()));
    }

    @Test
    void deleteCart_ShouldReturnNoContent_WhenCartIsDeleted() throws Exception {
        // Given
        Long cartId = 1L;

        // When & Then
        mockMvc.perform(delete("/api/v1/carts/{cartId}", cartId).contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("204"));
        verify(cartService).deleteCourseInCart(cartId);
    }

    @Test
    void updateCartStatus_ShouldReturnNoContent_WhenCartStatusIsUpdated() throws Exception {
        // Given
        Long cartId = 1L;

        // When & Then
        mockMvc.perform(put("/api/v1/carts/{cartId}", cartId).contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("204"));
        verify(cartService).updateCartBuyLater(cartId);
    }
}
