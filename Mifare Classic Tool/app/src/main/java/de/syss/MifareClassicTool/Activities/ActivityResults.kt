/*
 * Copyright 2026 Gerhard Klostermeier
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */

package de.syss.MifareClassicTool.Activities

import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts

/**
 * Activity result launchers, one for each request code.
 * This keeps the request code based result handling of the activities
 * while using the Activity Result API.
 * @param launchers The launchers mapped to their request codes.
 * @see registerActivityResults
 */
class ActivityResults(private val launchers: Map<Int, ActivityResultLauncher<Intent>>) {

    /**
     * Start an activity for a result.
     * @param intent The intent of the activity to start.
     * @param requestCode One of the request codes that were registered with
     * [registerActivityResults].
     */
    fun launch(intent: Intent, requestCode: Int) {
        launchers.getValue(requestCode).launch(intent)
    }
}

/**
 * Register an activity result launcher for each request code.
 * This must be done before the activity is created (e.g. while
 * initializing a property).
 * @param requestCodes All request codes the activity uses.
 * @param onResult Called with the request code, the result code and the
 * result data once an activity started with [ActivityResults.launch]
 * returns.
 * @return The launchers for the request codes.
 */
fun ComponentActivity.registerActivityResults(
    vararg requestCodes: Int,
    onResult: (requestCode: Int, resultCode: Int, data: Intent?) -> Unit
): ActivityResults {
    return ActivityResults(requestCodes.associateWith { requestCode ->
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            onResult(requestCode, it.resultCode, it.data)
        }
    })
}
