@org.springframework.modulith.ApplicationModule(
        displayName = "Learning",
        allowedDependencies = {"common", "identity :: **", "course :: **", "order :: **", "review :: **", "media :: **"
        })
package com.backend.elearning.learning;
