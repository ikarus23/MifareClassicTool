/*
 * Part of MIFARE Classic Tool (MCT). Licensed under the GNU General Public
 * License v3 (see LICENSE.txt in the repository root).
 */
package de.syss.MifareClassicTool;

import android.content.Context;

import java.io.File;
import java.util.TreeMap;

/**
 * Local storage for the "Nutzdaten verwalten" draft. The draft consists of
 * two dump files in the app's private storage:
 * <ul>
 * <li>{@link #SOURCE_FILE}: the blocks as they were copied (read-only reference
 * for the editor).</li>
 * <li>{@link #EDIT_FILE}: the last saved, editable version of the draft.</li>
 * </ul>
 * Both use the standard dump format (see {@link PayloadDraft}).
 */
public final class PayloadStore {

    /** Directory below the MCT home directory. */
    private static final String DRAFT_DIR = "payload-draft";
    /** Original blocks as copied. */
    public static final String SOURCE_FILE = "source.mct";
    /** Last saved editable draft. */
    public static final String EDIT_FILE = "edit.mct";

    private PayloadStore() {
    }

    /**
     * @param name One of {@link #SOURCE_FILE} or {@link #EDIT_FILE}.
     * @return The file in the draft directory.
     */
    public static File file(String name) {
        return Common.getFile(DRAFT_DIR + "/" + name);
    }

    /**
     * @return True if a complete draft (source and edit) exists.
     */
    public static boolean hasDraft() {
        return file(SOURCE_FILE).exists() && file(EDIT_FILE).exists();
    }

    /**
     * Load a draft file.
     * @param name {@link #SOURCE_FILE} or {@link #EDIT_FILE}.
     * @param context Context for error toasts.
     * @return Sector map or null if the file is missing or invalid.
     */
    public static TreeMap<Integer, String[]> load(String name, Context context) {
        File f = file(name);
        if (!f.exists()) {
            return null;
        }
        String[] lines = Common.readFileLineByLine(f, false, context);
        return PayloadDraft.parseDump(lines);
    }

    /**
     * Save a draft file, replacing the old content.
     * @param name {@link #SOURCE_FILE} or {@link #EDIT_FILE}.
     * @param sectors Sector map to store.
     * @return True on success.
     */
    public static boolean save(String name, TreeMap<Integer, String[]> sectors) {
        File f = file(name);
        File parent = f.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            return false;
        }
        return Common.saveFile(f, PayloadDraft.toDumpLines(sectors), false);
    }

    /**
     * Remove the complete draft.
     */
    public static void clear() {
        file(SOURCE_FILE).delete();
        file(EDIT_FILE).delete();
    }
}
