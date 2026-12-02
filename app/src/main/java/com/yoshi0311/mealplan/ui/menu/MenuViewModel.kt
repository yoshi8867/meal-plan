/*
 * Copyright (C) 2022 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.yoshi0311.mealplan.ui.menu

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import com.yoshi0311.mealplan.data.MenuRepository
import com.yoshi0311.mealplan.ui.menu.MenuUiState.Error
import com.yoshi0311.mealplan.ui.menu.MenuUiState.Loading
import com.yoshi0311.mealplan.ui.menu.MenuUiState.Success
import javax.inject.Inject

@HiltViewModel
class MenuViewModel @Inject constructor(
    private val menuRepository: MenuRepository
) : ViewModel() {

    val uiState: StateFlow<MenuUiState> = menuRepository
        .menus.map<List<String>, MenuUiState>(::Success)
        .catch { emit(Error(it)) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), Loading)

    fun addMenu(name: String) {
        viewModelScope.launch {
            menuRepository.add(name)
        }
    }
}

sealed interface MenuUiState {
    object Loading : MenuUiState
    data class Error(val throwable: Throwable) : MenuUiState
    data class Success(val data: List<String>) : MenuUiState
}
