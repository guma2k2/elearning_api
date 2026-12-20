@org.springframework.modulith.ApplicationModule(
        displayName = "Order",
        allowedDependencies = {"common :: **", "identity :: **", "course :: **", "payment :: **"}
)
package com.backend.elearning.order;
