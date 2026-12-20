package com.focuslock.core.common.validation

sealed interface ValidationResult {
    data object Valid : ValidationResult
    data class Invalid(val message: String) : ValidationResult
}

object InputValidator {
    const val MIN_ALLOWANCE_MINUTES = 1
    const val MAX_ALLOWANCE_MINUTES = 1440
    const val MIN_FOCUS_MINUTES = 1
    const val MAX_FOCUS_MINUTES = 480
    const val MIN_PASSCODE_LENGTH = 4
    const val MAX_PASSCODE_LENGTH = 8
    private val PACKAGE_REGEX = Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z0-9_]+)+$")
    private val PASSCODE_REGEX = Regex("^\\d{4,8}$")

    fun validateAllowanceMinutes(minutes: Int): ValidationResult = when {
        minutes < MIN_ALLOWANCE_MINUTES ->
            ValidationResult.Invalid("Daily allowance must be at least $MIN_ALLOWANCE_MINUTES minute.")
        minutes > MAX_ALLOWANCE_MINUTES ->
            ValidationResult.Invalid("Daily allowance cannot exceed $MAX_ALLOWANCE_MINUTES minutes (24 hours).")
        else -> ValidationResult.Valid
    }

    fun validateFocusMinutes(minutes: Int): ValidationResult = when {
        minutes < MIN_FOCUS_MINUTES ->
            ValidationResult.Invalid("Focus session must be at least $MIN_FOCUS_MINUTES minute.")
        minutes > MAX_FOCUS_MINUTES ->
            ValidationResult.Invalid("Focus session cannot exceed $MAX_FOCUS_MINUTES minutes (8 hours).")
        else -> ValidationResult.Valid
    }

    fun validateResetTime(hour: Int, minute: Int): ValidationResult = when {
        hour !in 0..23 -> ValidationResult.Invalid("Reset hour must be between 0 and 23.")
        minute !in 0..59 -> ValidationResult.Invalid("Reset minute must be between 0 and 59.")
        else -> ValidationResult.Valid
    }

    fun validateActiveDaysMask(mask: Int): ValidationResult =
        if (mask in 1..127) {
            ValidationResult.Valid
        } else {
            ValidationResult.Invalid("Select at least one active day of the week.")
        }

    fun validatePackageName(packageName: String): ValidationResult =
        if (PACKAGE_REGEX.matches(packageName)) {
            ValidationResult.Valid
        } else {
            ValidationResult.Invalid("Invalid Android package identifier.")
        }

    fun validateRecoveryPasscode(passcode: String): ValidationResult =
        if (PASSCODE_REGEX.matches(passcode)) {
            ValidationResult.Valid
        } else {
            ValidationResult.Invalid("Passcode must be $MIN_PASSCODE_LENGTH to $MAX_PASSCODE_LENGTH digits.")
        }
}
