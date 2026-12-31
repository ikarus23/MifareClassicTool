/*
 * Part of MIFARE Classic Tool (MCT). Licensed under the GNU General Public
 * License v3 (see LICENSE.txt in the repository root).
 */
package de.syss.MifareClassicTool.Activities;

import android.app.Activity;
import android.content.Intent;
import android.nfc.Tag;
import android.os.Bundle;
import android.util.SparseArray;
import android.util.SparseBooleanArray;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import de.syss.MifareClassicTool.Common;
import de.syss.MifareClassicTool.MCReader;
import de.syss.MifareClassicTool.PayloadDraft;
import de.syss.MifareClassicTool.PayloadStore;
import de.syss.MifareClassicTool.R;

/**
 * "Kopieren": read user data either from a local dump or directly from a tag
 * ("cardRead"), select user data blocks and take them over into the local
 * draft. This action never writes to a tag; writing is done by
 * {@link DataOverwriteActivity} ("cardWrite").
 */
public class DataCopyActivity extends BasicActivity {

    private static final int FC_OPEN_DUMP = 1;
    private static final int CKM_READ_TAG = 2;

    private TextView mStatus;
    private ListView mList;
    private TreeMap<Integer, String[]> mSource;
    private List<PayloadDraft.Block> mCopyable = new ArrayList<>();
    private final ExecutorService mWorker = Executors.newSingleThreadExecutor();

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_data_copy);
        mStatus = findViewById(R.id.textViewDataCopyStatus);
        mList = findViewById(R.id.listViewDataCopyBlocks);
        mList.setChoiceMode(ListView.CHOICE_MODE_MULTIPLE);
        mStatus.setText(R.string.text_data_copy_hint);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        mWorker.shutdownNow();
    }

    /**
     * Open the file chooser to select a local dump.
     * @param view The clicked view.
     */
    public void onOpenDump(View view) {
        Intent intent = new Intent(this, FileChooser.class);
        intent.putExtra(FileChooser.EXTRA_DIR,
                Common.getFile(Common.DUMPS_DIR).getAbsolutePath());
        intent.putExtra(FileChooser.EXTRA_TITLE,
                getString(R.string.text_open_dump_title));
        intent.putExtra(FileChooser.EXTRA_CHOOSER_TEXT,
                getString(R.string.text_data_choose_source_dump));
        intent.putExtra(FileChooser.EXTRA_BUTTON_TEXT,
                getString(R.string.action_data_copy));
        startActivityForResult(intent, FC_OPEN_DUMP);
    }

    /**
     * Read user data from the tag currently held to the phone. First the
     * keys are chosen (key file), then the tag is read.
     * @param view The clicked view.
     */
    public void onReadTag(View view) {
        final Tag tag = Common.getTag();
        if (tag == null) {
            Toast.makeText(this, R.string.info_data_hold_target, Toast.LENGTH_LONG).show();
            return;
        }
        // NFC I/O runs in the background, never on the UI thread.
        mStatus.setText(R.string.text_data_reading_tag);
        mWorker.execute(() -> {
            int count = -1;
            MCReader reader = null;
            try {
                reader = MCReader.get(tag);
                if (reader != null) {
                    reader.connect();
                    count = reader.getSectorCount();
                }
            } catch (Exception e) {
                count = -1;
            } finally {
                if (reader != null) {
                    reader.close();
                }
            }
            final int sectors = count;
            runOnUiThread(() -> {
                if (sectors <= 0) {
                    mStatus.setText(R.string.text_data_read_tag_failed);
                    Toast.makeText(this, R.string.info_data_tag_lost,
                            Toast.LENGTH_LONG).show();
                    return;
                }
                Intent intent = new Intent(this, KeyMapCreator.class);
                intent.putExtra(KeyMapCreator.EXTRA_KEYS_DIR,
                        Common.getFile(Common.KEYS_DIR).getAbsolutePath());
                intent.putExtra(KeyMapCreator.EXTRA_SECTOR_CHOOSER, false);
                intent.putExtra(KeyMapCreator.EXTRA_SECTOR_CHOOSER_FROM, 0);
                intent.putExtra(KeyMapCreator.EXTRA_SECTOR_CHOOSER_TO, sectors - 1);
                intent.putExtra(KeyMapCreator.EXTRA_BUTTON_TEXT,
                        getString(R.string.action_data_read_tag));
                startActivityForResult(intent, CKM_READ_TAG);
            });
        });
    }

    @Override
    public void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == FC_OPEN_DUMP && resultCode == Activity.RESULT_OK
                && data != null) {
            loadDump(data.getStringExtra(FileChooser.EXTRA_CHOSEN_FILE));
        } else if (requestCode == CKM_READ_TAG && resultCode == Activity.RESULT_OK) {
            readTag();
        }
    }

    /**
     * Read the tag with the keys from the key map (background thread).
     * Blocks that cannot be read stay unavailable for copying.
     */
    private void readTag() {
        final Tag tag = Common.getTag();
        final SparseArray<byte[][]> keys = Common.getKeyMap();
        if (tag == null || keys == null) {
            Toast.makeText(this, R.string.info_data_hold_target, Toast.LENGTH_LONG).show();
            return;
        }
        mStatus.setText(R.string.text_data_reading_tag);
        mWorker.execute(() -> {
            final TreeMap<Integer, String[]> result = new TreeMap<>();
            boolean ok = false;
            MCReader reader = null;
            try {
                reader = MCReader.get(tag);
                if (reader != null) {
                    reader.connect();
                    SparseArray<String[]> read = reader.readAsMuchAsPossible(keys);
                    if (read != null) {
                        for (int i = 0; i < read.size(); i++) {
                            int sector = read.keyAt(i);
                            String[] blocks = read.valueAt(i);
                            if (blocks == null
                                    || blocks.length != PayloadDraft.blocksInSector(sector)) {
                                continue;
                            }
                            String[] clean = new String[blocks.length];
                            for (int b = 0; b < blocks.length; b++) {
                                clean[b] = blocks[b] == null
                                        ? PayloadDraft.NO_DATA : blocks[b];
                            }
                            result.put(sector, clean);
                        }
                        ok = !result.isEmpty();
                    }
                }
            } catch (Exception e) {
                ok = false;
            } finally {
                if (reader != null) {
                    reader.close();
                }
            }
            final boolean success = ok;
            runOnUiThread(() -> {
                if (success) {
                    showSource(result);
                } else {
                    mStatus.setText(R.string.text_data_read_tag_failed);
                    Toast.makeText(this, R.string.info_data_tag_lost,
                            Toast.LENGTH_LONG).show();
                }
            });
        });
    }

    /**
     * Read a local dump and list its user data blocks.
     * @param path Path of the dump file.
     */
    private void loadDump(String path) {
        String[] lines = path == null ? null
                : Common.readFileLineByLine(new File(path), false, this);
        TreeMap<Integer, String[]> sectors = PayloadDraft.parseDump(lines);
        if (sectors == null) {
            Toast.makeText(this, R.string.info_data_source_invalid,
                    Toast.LENGTH_LONG).show();
            return;
        }
        showSource(sectors);
    }

    /**
     * Show the user data blocks of a source (dump or tag) for selection.
     * @param sectors Source sectors.
     */
    private void showSource(TreeMap<Integer, String[]> sectors) {
        mSource = sectors;
        mCopyable = PayloadDraft.copyableBlocks(sectors);
        List<String> labels = new ArrayList<>();
        for (PayloadDraft.Block b : mCopyable) {
            labels.add(getString(R.string.text_data_block_label,
                    b.sector, b.block, b.data));
        }
        mList.setAdapter(new ArrayAdapter<>(this,
                android.R.layout.simple_list_item_multiple_choice, labels));
        mList.clearChoices();
        for (int i = 0; i < mCopyable.size(); i++) {
            mList.setItemChecked(i, true);
        }
        if (mCopyable.isEmpty()) {
            mStatus.setText(R.string.text_data_copy_no_blocks);
        } else {
            mStatus.setText(getString(R.string.text_data_copy_select,
                    mCopyable.size()));
        }
    }

    /**
     * Take the selected blocks over into the local draft. An existing draft
     * is replaced.
     * @param view The clicked view.
     */
    public void onTakeOver(View view) {
        if (saveSelection()) {
            finish();
        }
    }

    /**
     * Copy and paste in one step: take the selected blocks into the draft
     * and open the overwrite action, which writes them to the target tag
     * ("cardWrite") after its own checks and confirmation.
     * @param view The clicked view.
     */
    public void onTakeOverAndWrite(View view) {
        if (saveSelection()) {
            startActivity(new Intent(this, DataOverwriteActivity.class));
            finish();
        }
    }

    /**
     * Save the selected blocks as draft.
     * @return True if the draft was saved.
     */
    private boolean saveSelection() {
        if (mSource == null) {
            Toast.makeText(this, R.string.info_data_no_source,
                    Toast.LENGTH_LONG).show();
            return false;
        }
        SparseBooleanArray checked = mList.getCheckedItemPositions();
        List<String> selected = new ArrayList<>();
        for (int i = 0; i < mCopyable.size(); i++) {
            if (checked.get(i)) {
                PayloadDraft.Block b = mCopyable.get(i);
                selected.add(PayloadDraft.key(b.sector, b.block));
            }
        }
        if (selected.isEmpty()) {
            Toast.makeText(this, R.string.info_data_no_blocks_selected,
                    Toast.LENGTH_LONG).show();
            return false;
        }
        TreeMap<Integer, String[]> draft =
                PayloadDraft.draftFromSelection(mSource, selected);
        // Source and editable draft start identical.
        boolean ok = PayloadStore.save(PayloadStore.SOURCE_FILE, draft)
                && PayloadStore.save(PayloadStore.EDIT_FILE, draft);
        Toast.makeText(this,
                ok ? getString(R.string.info_data_draft_saved, selected.size())
                        : getString(R.string.info_save_error),
                Toast.LENGTH_LONG).show();
        return ok;
    }
}
