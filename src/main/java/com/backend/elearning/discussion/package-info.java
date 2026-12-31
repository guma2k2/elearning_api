@org.springframework.modulith.ApplicationModule(
        displayName = "Discussion",
        allowedDependencies = {
            "common",
            "identity :: **",
            "course :: **",
            "order :: **",
            "learning :: **",
            "media :: **"
        })
package com.backend.elearning.discussion;
