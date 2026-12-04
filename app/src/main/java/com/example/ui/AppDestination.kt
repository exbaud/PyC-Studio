package com.example.ui

import kotlinx.serialization.Serializable

@Serializable
sealed interface AppDestination {
  @Serializable data object Themes : AppDestination

  @Serializable data object Editor : AppDestination

  @Serializable data object Terminal : AppDestination

  @Serializable data object Notes : AppDestination

  @Serializable data object Settings : AppDestination
}
