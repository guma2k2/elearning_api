package com.backend.elearning.order.controller;

import com.backend.elearning.common.response.ApiResponse;
import com.backend.elearning.order.model.CartListGetVM;
import com.backend.elearning.order.service.CartService;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class CartController {

    private final CartService cartService;

    public CartController(CartService cartService) {
        this.cartService = cartService;
    }

    @PostMapping("/carts/add-to-cart/course/{courseId}")
    public ResponseEntity<ApiResponse<CartListGetVM>> addToCart(@PathVariable("courseId") Long courseId) {
        CartListGetVM cartListGetVM = cartService.addCourseToCart(courseId);
        return ResponseEntity.ok(ApiResponse.success(cartListGetVM));
    }

    @GetMapping("/carts")
    public ResponseEntity<ApiResponse<List<CartListGetVM>>> listCartForCustomer() {
        List<CartListGetVM> cartListGetVMS = cartService.listCartForUser();
        return ResponseEntity.ok(ApiResponse.success(cartListGetVMS));
    }

    @DeleteMapping("/carts/{cartId}")
    public ResponseEntity<ApiResponse<Void>> deleteCart(@PathVariable("cartId") Long cartId) {
        cartService.deleteCourseInCart(cartId);
        return ResponseEntity.ok(ApiResponse.successWithNoContent());
    }

    @PutMapping("/carts/{cartId}")
    public ResponseEntity<ApiResponse<Void>> updateCartStatus(@PathVariable("cartId") Long cartId) {
        cartService.updateCartBuyLater(cartId);
        return ResponseEntity.ok(ApiResponse.successWithNoContent());
    }
}
