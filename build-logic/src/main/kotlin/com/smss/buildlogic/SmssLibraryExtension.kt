package com.smss.buildlogic

import org.gradle.api.provider.Property

/**
 * `smssLibrary { ... }` block of the smss.library convention.
 *
 * `requireFullBranchCoverage` switches on the 100 % branch gate for calculation code (D-32);
 * smss-loan-math sets it to true. Default false.
 */
abstract class SmssLibraryExtension {
    abstract val requireFullBranchCoverage: Property<Boolean>
}
