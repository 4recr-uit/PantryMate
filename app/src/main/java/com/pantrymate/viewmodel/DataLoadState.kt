package com.pantrymate.viewmodel

sealed interface DataLoadState {
    data object Loading : DataLoadState
    data object Ready : DataLoadState
    data object Error : DataLoadState
}