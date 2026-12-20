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

package com.yoshi0311.mealplan.ui

import android.os.Bundle
import com.yoshi0311.mealplan.ui.theme.MyApplicationTheme
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.yoshi0311.mealplan.data.sync.SyncManager
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var sync: SyncManager

    private val startedOn = java.time.LocalDate.now()

    /**
     * 켜 둔 채 날이 바뀌었으면 화면을 새로 띄운다 — "오늘"·"이번 주"를 ViewModel 들이 만들 때 한 번만 잡기 때문.
     * ponytail: 통째로 다시 띄운다(열어 둔 시트·입력은 버려진다). 그게 거슬리면 today 를 Flow 로 바꿔 화면만 다시 그리게 할 것
     */
    override fun onStart() {
        super.onStart()
        if (java.time.LocalDate.now() != startedOn) {
            finish()
            startActivity(android.content.Intent(this, javaClass))
        }
    }

    /** 앱을 켜거나 다시 돌아올 때마다 한 번 맞춘다 */
    override fun onResume() {
        super.onResume()
        sync.requestSync(0)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(
                lightScrim = android.graphics.Color.TRANSPARENT,
                darkScrim = android.graphics.Color.TRANSPARENT
            )
        )
        super.onCreate(savedInstanceState)
        setContent {
            MyApplicationTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    MainNavigation()
                }
            }
        }
    }
}
