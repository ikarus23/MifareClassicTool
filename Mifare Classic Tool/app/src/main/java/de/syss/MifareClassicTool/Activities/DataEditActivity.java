/*
 * Part of MIFARE Classic Tool (MCT). Licensed under the GNU General Public
 * License v3 (see LICENSE.txt in the repository root).
 */
package de.syss.MifareClassicTool.Activities;

import android.graphics.Color;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import de.syss.MifareClassicTool.PayloadDraft;
import de.syss.MifareClassicTool.PayloadStore;
import de.syss.MifareClassicTool.R;

/**
 * "Bearbeiten": per-block hex editor for the local draft. Each block shows its
 * block number, the original data (as copied) and the editable version.
 * Invalid input is marked at its block and does not change the working copy.
 */
public class DataEditActivity extends BasicActivity {

    private LinearLayout mRows;
    private TextView mStatus;
    private List<PayloadDraft.Block> mBlocks;
    /** Last saved draft, the base for "discard". */
    private TreeMap<Integer, String[]> mSaved;
    /** Valid, current values per block key. */
    private final Map<String, String> mWorking = new LinkedHashMap<>();
    /** Blocks whose current input is invalid. */
    private final Set<String> mInvalid = new LinkedHashSet<>();
    private final Map<String, EditText> mInputs = new LinkedHashMap<>();
    private final Map<String, TextView> mErrors = new LinkedHashMap<>();
    /** True while values are set programmatically (no validation). */
    private boolean mSetting = false;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_data_edit);
        mRows = findViewById(R.id.linearLayoutDataEditBlocks);
        mStatus = findViewById(R.id.textViewDataEditStatus);

        TreeMap<Integer, String[]> source = PayloadStore.load(
                PayloadStore.SOURCE_FILE, this);
        mSaved = PayloadStore.load(PayloadStore.EDIT_FILE, this);
        if (source == null || mSaved == null) {
            Toast.makeText(this, R.string.info_data_no_draft, Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        mBlocks = PayloadDraft.draftBlocks(mSaved);
        if (mBlocks.isEmpty()) {
            Toast.makeText(this, R.string.info_data_no_draft, Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        for (PayloadDraft.Block b : mBlocks) {
            String key = PayloadDraft.key(b.sector, b.block);
            String original = source.containsKey(b.sector)
                    ? source.get(b.sector)[b.block] : PayloadDraft.NO_DATA;
            addRow(b, key, original);
        }
        resetToSaved();
    }

    /**
     * Create the visual row for one block.
     * @param b The block.
     * @param key Block key.
     * @param original Data as copied.
     */
    private void addRow(final PayloadDraft.Block b, final String key, String original) {
        TextView header = new TextView(this);
        header.setText(getString(R.string.text_data_block_header, b.sector, b.block));
        header.setTextSize(16);
        header.setPadding(0, 24, 0, 4);
        mRows.addView(header);

        TextView orig = new TextView(this);
        orig.setText(getString(R.string.text_data_original, original));
        orig.setTypeface(android.graphics.Typeface.MONOSPACE);
        mRows.addView(orig);

        final EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setTypeface(android.graphics.Typeface.MONOSPACE);
        input.setHint(R.string.hint_data_block_input);
        mRows.addView(input);

        final TextView error = new TextView(this);
        error.setTextColor(Color.RED);
        error.setVisibility(View.GONE);
        mRows.addView(error);

        input.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                if (!mSetting) {
                    onInputChanged(key, s.toString(), error);
                }
            }
        });
        mInputs.put(key, input);
        mErrors.put(key, error);
    }

    /**
     * Validate one input. Valid input updates the working copy, invalid input
     * is marked and leaves the working copy unchanged.
     * @param key Block key.
     * @param text Text entered by the user.
     * @param error Error view of the block.
     */
    private void onInputChanged(String key, String text, TextView error) {
        String normalized = PayloadDraft.normalizeBlockInput(text);
        if (normalized == null) {
            mInvalid.add(key);
            error.setText(R.string.info_data_invalid_block);
            error.setVisibility(View.VISIBLE);
        } else {
            mInvalid.remove(key);
            mWorking.put(key, normalized);
            error.setVisibility(View.GONE);
        }
        updateStatus();
    }

    /**
     * Show the number of invalid blocks and the changed blocks.
     */
    private void updateStatus() {
        if (!mInvalid.isEmpty()) {
            mStatus.setText(getString(R.string.info_data_fix_before_save,
                    mInvalid.size()));
        } else {
            mStatus.setText(getString(R.string.text_data_edit_hint, mBlocks.size()));
        }
    }

    /**
     * Fill the inputs with the last saved draft values.
     */
    private void resetToSaved() {
        mInvalid.clear();
        mWorking.clear();
        mSetting = true;
        for (PayloadDraft.Block b : mBlocks) {
            String key = PayloadDraft.key(b.sector, b.block);
            EditText input = mInputs.get(key);
            input.setText(b.data);
            mErrors.get(key).setVisibility(View.GONE);
            mWorking.put(key, b.data);
        }
        mSetting = false;
        updateStatus();
    }

    /**
     * Save the valid working copy as the new draft. Refused while any
     * block is invalid.
     * @param view The clicked view.
     */
    public void onSaveChanges(View view) {
        if (!mInvalid.isEmpty()) {
            Toast.makeText(this, getString(R.string.info_data_fix_before_save,
                    mInvalid.size()), Toast.LENGTH_LONG).show();
            return;
        }
        TreeMap<Integer, String[]> updated = new TreeMap<>();
        for (Map.Entry<Integer, String[]> e : mSaved.entrySet()) {
            updated.put(e.getKey(), e.getValue().clone());
        }
        for (PayloadDraft.Block b : mBlocks) {
            updated.get(b.sector)[b.block] =
                    mWorking.get(PayloadDraft.key(b.sector, b.block));
        }
        if (PayloadStore.save(PayloadStore.EDIT_FILE, updated)) {
            mSaved = updated;
            Toast.makeText(this, R.string.info_data_changes_saved,
                    Toast.LENGTH_SHORT).show();
        } else {
            Toast.makeText(this, R.string.info_save_error, Toast.LENGTH_LONG).show();
        }
    }

    /**
     * Discard unsaved edits. The last saved draft is restored.
     * @param view The clicked view.
     */
    public void onDiscardChanges(View view) {
        resetToSaved();
        Toast.makeText(this, R.string.info_data_changes_discarded,
                Toast.LENGTH_SHORT).show();
    }
}
