package com.backend.elearning.order.service;

import com.backend.elearning.order.model.CartListGetVM;
import java.util.List;

public interface CartService {

    CartListGetVM addCourseToCart(Long courseId);

    void deleteCourseInCart(Long cartId);

    void updateCartBuyLater(Long cartId);

    List<CartListGetVM> listCartForUser();
}
