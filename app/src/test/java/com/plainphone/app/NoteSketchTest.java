package com.plainphone.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.json.JSONObject;
import org.junit.Test;

public class NoteSketchTest {

    @Test
    public void pinnedAndSketchSurviveTheJson() throws Exception {
        Note n = Note.createSketch();
        n.pinned = true;
        n.sketch = "[{\"t\":\"rect\",\"c\":-1,\"w\":2,\"a\":1,\"b\":2,\"d\":30,\"e\":40}]";
        Note back = Note.fromJson(n.toJson());
        assertTrue(back.pinned);
        assertTrue(back.isSketch());
        assertEquals(n.sketch, back.sketch);
    }

    @Test
    public void aTextNoteStaysAPlainTextNote() throws Exception {
        Note n = Note.create();
        n.text = "milk";
        JSONObject json = n.toJson();
        assertFalse(json.has("sketch"));
        assertFalse(json.has("pinned"));
        Note back = Note.fromJson(json);
        assertNull(back.sketch);
        assertFalse(back.pinned);
        assertFalse(back.isSketch());
    }
}
