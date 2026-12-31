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
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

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
 * "Überschreiben": writes the selected draft blocks to the user's own target
 * tag. Only keys from the key file chosen by the user are used. Before the
 * first write every target block is read and compared; any unreadable block
 * aborts the process. Every written block is read back.
 */
public class DataOverwriteActivity extends BasicActivity {

    private static final int CKM_OVERWRITE = 1;

    private static final int ST_PENDING = 0;
    private static final int ST_SKIPPED = 1;
    private static final int ST_VERIFIED = 2;
    private static final int ST_UNKNOWN = 3;
    private static final int ST_NOT_WRITTEN = 4;

    /** One block to compare and write. */
    private static final class Change {
        final PayloadDraft.Block block;
        final String next;
        String current;
        int status;

        Change(PayloadDraft.Block block, String next, String current, int status) {
            this.block = block;
            this.next = next;
            this.current = current;
            this.status = status;
        }
    }

    private TextView mStatus;
    private LinearLayout mRows;
    private Button mCheckButton;
    private Button mWriteButton;
    private TreeMap<Integer, String[]> mDraft;
    private List<PayloadDraft.Block> mBlocks;
    private List<Change> mChanges = null;
    /** UID of the tag the current check belongs to. */
    private String mCheckedUid = null;
    private boolean mBusy = false;
    private final ExecutorService mWorker = Executors.newSingleThreadExecutor();

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_data_overwrite);
        mStatus = findViewById(R.id.textViewDataOverwriteStatus);
        mRows = findViewById(R.id.linearLayoutDataOverwriteRows);
        mCheckButton = findViewById(R.id.buttonDataOverwriteCheck);
        mWriteButton = findViewById(R.id.buttonDataOverwriteWrite);

        mDraft = PayloadStore.load(PayloadStore.EDIT_FILE, this);
        mBlocks = mDraft == null ? new ArrayList<PayloadDraft.Block>()
                : PayloadDraft.draftBlocks(mDraft);
        if (mBlocks.isEmpty()) {
            Toast.makeText(this, R.string.info_data_no_draft, Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        mStatus.setText(R.string.text_data_overwrite_hold_tag);
        mWriteButton.setEnabled(false);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        mWorker.shutdownNow();
    }

    /**
     * A new tag was presented. If it differs from the checked tag, the
     * check is discarded and must be repeated.
     * @param intent The new Intent.
     */
    @Override
    public void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        String uid = currentUid();
        if (mCheckedUid != null && uid != null && !uid.equals(mCheckedUid)
                && !mBusy) {
            resetCheck();
            mStatus.setText(R.string.info_data_target_changed);
        }
    }

    /**
     * @return UID (hex) of the tag currently held to the phone, or null.
     */
    private String currentUid() {
        Tag tag = Common.getTag();
        return tag == null ? null : Common.bytes2Hex(tag.getId());
    }

    /**
     * Forget the current comparison and its results.
     */
    private void resetCheck() {
        mCheckedUid = null;
        mChanges = null;
        mRows.removeAllViews();
        mWriteButton.setEnabled(false);
    }

    /**
     * Select the keys (key file) and start the comparison of the target.
     * @param view The clicked view.
     */
    public void onCheckTarget(View view) {
        if (mBusy) {
            return;
        }
        if (currentUid() == null) {
            Toast.makeText(this, R.string.info_data_hold_target, Toast.LENGTH_LONG).show();
            return;
        }
        int from = Integer.MAX_VALUE;
        int to = Integer.MIN_VALUE;
        for (PayloadDraft.Block b : mBlocks) {
            from = Math.min(from, b.sector);
            to = Math.max(to, b.sector);
        }
        Intent intent = new Intent(this, KeyMapCreator.class);
        intent.putExtra(KeyMapCreator.EXTRA_KEYS_DIR,
                Common.getFile(Common.KEYS_DIR).getAbsolutePath());
        intent.putExtra(KeyMapCreator.EXTRA_SECTOR_CHOOSER, false);
        intent.putExtra(KeyMapCreator.EXTRA_SECTOR_CHOOSER_FROM, from);
        intent.putExtra(KeyMapCreator.EXTRA_SECTOR_CHOOSER_TO, to);
        intent.putExtra(KeyMapCreator.EXTRA_BUTTON_TEXT,
                getString(R.string.action_data_check_target));
        startActivityForResult(intent, CKM_OVERWRITE);
    }

    @Override
    public void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == CKM_OVERWRITE && resultCode == Activity.RESULT_OK) {
            runCheck();
        }
    }

    /**
     * Read every target block with the known keys and compare it with the
     * draft. Runs in the background; nothing is written here.
     */
    private void runCheck() {
        final String uid = currentUid();
        final SparseArray<byte[][]> keys = Common.getKeyMap();
        if (uid == null || keys == null) {
            Toast.makeText(this, R.string.info_data_hold_target, Toast.LENGTH_LONG).show();
            return;
        }
        mBusy = true;
        mStatus.setText(R.string.text_data_overwrite_checking);
        mWorker.execute(() -> {
            final List<Change> result = new ArrayList<>();
            String error = null;
            MCReader reader = null;
            try {
                Tag tag = Common.getTag();
                reader = tag == null ? null : MCReader.get(tag);
                if (reader == null) {
                    error = getString(R.string.info_data_hold_target);
                } else {
                    reader.connect();
                    for (PayloadDraft.Block b : mBlocks) {
                        String[] sectorData = readSector(reader, keys, b.sector);
                        if (sectorData == null) {
                            error = getString(R.string.info_data_no_key_for_sector, b.sector);
                            break;
                        }
                        String current = sectorData[b.block];
                        if (current == null || current.equals(MCReader.NO_DATA)) {
                            error = getString(R.string.info_data_unreadable_block,
                                    b.sector, b.block);
                            break;
                        }
                        int status = PayloadDraft.isUnchanged(current, b.data)
                                ? ST_SKIPPED : ST_PENDING;
                        result.add(new Change(b, b.data, current, status));
                    }
                }
            } catch (Exception e) {
                error = getString(R.string.info_data_tag_lost);
            } finally {
                if (reader != null) {
                    reader.close();
                }
            }
            final String finalError = error;
            final boolean sameTag = uid.equals(currentUid());
            runOnUiThread(() -> {
                mBusy = false;
                if (finalError != null || !sameTag) {
                    mChanges = null;
                    mCheckedUid = null;
                    mStatus.setText(getString(R.string.info_data_check_failed,
                            finalError != null ? finalError
                                    : getString(R.string.info_data_target_changed)));
                    mRows.removeAllViews();
                    mWriteButton.setEnabled(false);
                    return;
                }
                mChanges = result;
                mCheckedUid = uid;
                renderChanges();
                boolean hasPending = false;
                for (Change c : result) {
                    hasPending |= c.status == ST_PENDING;
                }
                mStatus.setText(hasPending
                        ? R.string.text_data_overwrite_ready
                        : R.string.info_data_nothing_to_write);
                mWriteButton.setEnabled(hasPending);
            });
        });
    }

    /**
     * Read one sector with the known keys (key A first, then key B).
     * @return Sector blocks or null if neither key works.
     */
    private String[] readSector(MCReader reader, SparseArray<byte[][]> keys,
            int sector) throws Exception {
        byte[][] k = keys.get(sector);
        if (k == null) {
            return null;
        }
        String[] data = null;
        if (k[0] != null) {
            data = reader.readSector(sector, k[0], false);
        }
        if (data == null && k[1] != null) {
            data = reader.readSector(sector, k[1], true);
        }
        return data;
    }

    /**
     * Show current and new data per block.
     */
    private void renderChanges() {
        mRows.removeAllViews();
        if (mChanges == null) {
            return;
        }
        for (Change c : mChanges) {
            TextView t = new TextView(this);
            t.setTypeface(android.graphics.Typeface.MONOSPACE);
            t.setText(getString(R.string.text_data_change_row,
                    c.block.sector, c.block.block, c.current, c.next,
                    statusText(c.status)));
            t.setPadding(0, 12, 0, 12);
            mRows.addView(t);
        }
    }

    private String statusText(int status) {
        switch (status) {
            case ST_SKIPPED: return getString(R.string.status_data_skipped);
            case ST_VERIFIED: return getString(R.string.status_data_verified);
            case ST_UNKNOWN: return getString(R.string.status_data_unknown);
            case ST_NOT_WRITTEN: return getString(R.string.status_data_not_written);
            default: return getString(R.string.status_data_pending);
        }
    }

    /**
     * Start writing. Only possible after a successful check of the same tag.
     * @param view The clicked view.
     */
    public void onWriteNow(View view) {
        if (mBusy || mChanges == null || mCheckedUid == null) {
            return;
        }
        if (!mCheckedUid.equals(currentUid())) {
            resetCheck();
            mStatus.setText(R.string.info_data_target_changed);
            return;
        }
        final SparseArray<byte[][]> keys = Common.getKeyMap();
        // Permission check before the first write access: every sector with
        // a pending block needs a known key. Nothing is written here.
        int pending = 0;
        for (Change c : mChanges) {
            if (c.status != ST_PENDING) {
                continue;
            }
            byte[][] k = keys == null ? null : keys.get(c.block.sector);
            if (k == null || (k[0] == null && k[1] == null)) {
                mStatus.setText(getString(R.string.info_data_check_failed,
                        getString(R.string.info_data_no_key_for_sector,
                                c.block.sector)));
                return;
            }
            pending++;
        }
        if (pending == 0) {
            mStatus.setText(R.string.info_data_nothing_to_write);
            return;
        }
        // Explicit confirmation: nothing is written before "Jetzt überschreiben".
        new android.app.AlertDialog.Builder(this)
                .setTitle(R.string.title_data_confirm_overwrite)
                .setMessage(getString(R.string.text_data_confirm_overwrite, pending))
                .setPositiveButton(R.string.action_data_write_now,
                        (dialog, which) -> startWrite(keys))
                .setNegativeButton(android.R.string.cancel, (dialog, which) ->
                        mStatus.setText(R.string.info_data_write_cancelled))
                .setCancelable(true)
                .show();
    }

    /**
     * Start the write run after the user confirmed it. Checks again that the
     * same tag is still held.
     * @param keys Key map from the key file used for the check.
     */
    private void startWrite(final SparseArray<byte[][]> keys) {
        if (mBusy || mChanges == null || mCheckedUid == null) {
            return;
        }
        if (!mCheckedUid.equals(currentUid())) {
            resetCheck();
            mStatus.setText(R.string.info_data_target_changed);
            return;
        }
        mBusy = true;
        mWriteButton.setEnabled(false);
        mStatus.setText(R.string.text_data_overwrite_writing);
        final String uid = mCheckedUid;
        mWorker.execute(() -> {
            MCReader reader = null;
            String stopReason = null;
            try {
                Tag tag = Common.getTag();
                reader = tag == null ? null : MCReader.get(tag);
                if (reader == null) {
                    stopReason = getString(R.string.info_data_tag_lost);
                } else {
                    reader.connect();
                }
                for (Change c : mChanges) {
                    if (stopReason != null) {
                        break;
                    }
                    if (c.status != ST_PENDING) {
                        continue;
                    }
                    if (!uid.equals(currentUid()) || !reader.isConnected()) {
                        stopReason = getString(R.string.info_data_tag_lost);
                        break;
                    }
                    if (!PayloadDraft.isUserDataBlock(c.block.sector, c.block.block)) {
                        stopReason = getString(R.string.info_data_protected_block);
                        break;
                    }
                    byte[] bytes = Common.hex2Bytes(c.next);
                    byte[][] k = keys.get(c.block.sector);
                    int written = -1;
                    if (k != null && k[1] != null) {
                        written = reader.writeBlock(c.block.sector, c.block.block,
                                bytes, k[1], true);
                    }
                    if (written != 0 && k != null && k[0] != null) {
                        written = reader.writeBlock(c.block.sector, c.block.block,
                                bytes, k[0], false);
                    }
                    // Read back to verify (or to classify a failed attempt).
                    String after = null;
                    try {
                        String[] sector = readSector(reader, keys, c.block.sector);
                        if (sector != null) {
                            after = sector[c.block.block];
                        }
                    } catch (Exception e) {
                        after = null;
                    }
                    if (written == 0 && c.next.equalsIgnoreCase(after)) {
                        c.status = ST_VERIFIED;
                    } else if (written != 0 && c.current.equalsIgnoreCase(after)) {
                        c.status = ST_NOT_WRITTEN;
                        stopReason = getString(R.string.info_data_write_error);
                        break;
                    } else {
                        c.status = ST_UNKNOWN;
                        stopReason = getString(R.string.info_data_write_error);
                        break;
                    }
                }
            } catch (Exception e) {
                stopReason = getString(R.string.info_data_tag_lost);
            } finally {
                if (reader != null) {
                    reader.close();
                }
            }
            final String finalReason = stopReason;
            runOnUiThread(() -> {
                mBusy = false;
                renderChanges();
                mCheckedUid = null;
                StringBuilder msg = new StringBuilder();
                msg.append(finalReason == null
                        ? getString(R.string.info_data_write_done)
                        : getString(R.string.info_data_write_stopped, finalReason));
                mStatus.setText(msg.toString());
                // Offer a new comparison (the tag may be presented again).
                mCheckButton.setText(R.string.action_data_recheck);
            });
        });
    }
}
