@org.springframework.modulith.ApplicationModule(
        displayName = "Composition",
        allowedDependencies = {"common :: **", "identity :: **", "course :: **", "order :: **", "review :: **", "classroom :: **", "learning :: **"}
)
package com.backend.elearning.composition;
