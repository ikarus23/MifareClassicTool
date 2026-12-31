/*
 * Part of MIFARE Classic Tool (MCT). Licensed under the GNU General Public
 * License v3 (see LICENSE.txt in the repository root).
 */
package de.syss.MifareClassicTool.Activities;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;

import java.util.TreeMap;

import de.syss.MifareClassicTool.PayloadDraft;
import de.syss.MifareClassicTool.PayloadStore;
import de.syss.MifareClassicTool.R;

/**
 * Entry point of "Nutzdaten verwalten": offers the three actions copy,
 * edit and overwrite for user data blocks of your own tags.
 */
public class DataManagementActivity extends BasicActivity {

    private TextView mStatus;
    private Button mEditButton;
    private Button mOverwriteButton;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_data_management);
        mStatus = findViewById(R.id.textViewDataManagementStatus);
        mEditButton = findViewById(R.id.buttonDataManagementEdit);
        mOverwriteButton = findViewById(R.id.buttonDataManagementOverwrite);
    }

    @Override
    public void onResume() {
        super.onResume();
        updateStatus();
    }

    /**
     * Show how many blocks the current draft contains and enable the
     * actions that need a draft.
     */
    private void updateStatus() {
        boolean hasDraft = PayloadStore.hasDraft();
        int blocks = 0;
        if (hasDraft) {
            TreeMap<Integer, String[]> edit = PayloadStore.load(
                    PayloadStore.EDIT_FILE, this);
            if (edit != null) {
                blocks = PayloadDraft.draftBlocks(edit).size();
            }
        }
        if (hasDraft && blocks > 0) {
            mStatus.setText(getString(R.string.text_data_draft_status, blocks));
        } else {
            mStatus.setText(R.string.text_data_draft_status_none);
        }
        mEditButton.setEnabled(hasDraft && blocks > 0);
        mOverwriteButton.setEnabled(hasDraft && blocks > 0);
    }

    /**
     * Open the copy action.
     * @param view The clicked view.
     */
    public void onOpenDataCopy(View view) {
        startActivity(new Intent(this, DataCopyActivity.class));
    }

    /**
     * Open the editor for the draft.
     * @param view The clicked view.
     */
    public void onOpenDataEdit(View view) {
        startActivity(new Intent(this, DataEditActivity.class));
    }

    /**
     * Open the overwrite action for the draft.
     * @param view The clicked view.
     */
    public void onOpenDataOverwrite(View view) {
        startActivity(new Intent(this, DataOverwriteActivity.class));
    }
}
