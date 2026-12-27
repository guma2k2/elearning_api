@org.springframework.modulith.ApplicationModule(
        displayName = "Notification",
        allowedDependencies = {
            "common",
            "identity :: **",
            "course :: **",
            "order :: **",
            "payment :: **",
            "discussion :: **"
        })
package com.backend.elearning.notification;
