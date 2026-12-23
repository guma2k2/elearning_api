@org.springframework.modulith.ApplicationModule(
        displayName = "Analytics",
        allowedDependencies = {
            "common",
            "identity :: **",
            "course :: **",
            "order :: **",
            "payment :: **",
            "review :: **",
            "learning :: **"
        })
package com.backend.elearning.analytics;
