package com.bettermyskoda.core.model

/**
 * User's appearance / theme choice for the app UI.
 * - [System] follows the device setting (MB Light / MB Dark).
 * - [Light] = MB Light, [Dark] = MB Dark (kept enum names for persisted DataStore compatibility).
 * - [MambaLime] = Dark Mode + Mamba Lime.
 * - [ItalyBlue] = Light Mode + Pastel / Italy Blue.
 */
enum class ThemeMode { System, Light, Dark, MambaLime, ItalyBlue }
