package com.plainphone.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.json.JSONObject;
import org.junit.Test;

public class MapDarkTest {

    private static int red(String rgba) {
        return Integer.parseInt(rgba.substring(rgba.indexOf('(') + 1, rgba.indexOf(',')));
    }

    @Test
    public void whiteBecomesDarkAndBlackBecomesLight() {
        assertTrue(red(MapDark.flip("#ffffff")) < 40);
        assertTrue(red(MapDark.flip("#000000")) > 200);
    }

    @Test
    public void transparencyIsKept() {
        assertTrue(MapDark.flip("rgba(255,255,255,0.5)").endsWith("0.500)"));
    }

    @Test
    public void notAColourIsLeftAlone() {
        assertEquals("interpolate", MapDark.flip("interpolate"));
    }

    @Test
    public void everyColourInAStyleIsFlipped() throws Exception {
        String style = "{\"layers\":[{\"id\":\"a\",\"type\":\"background\",\"paint\":{\"background-color\":\"#ffffff\",\"background-opacity\":1}},"
                + "{\"id\":\"b\",\"type\":\"line\",\"paint\":{\"line-color\":[\"interpolate\",[\"linear\"],[\"zoom\"],5,\"#000000\",10,\"#ffffff\"]}}]}";
        JSONObject out = new JSONObject(MapDark.apply(style));
        String bg = out.getJSONArray("layers").getJSONObject(0).getJSONObject("paint").getString("background-color");
        assertTrue(red(bg) < 40);
        assertEquals(1, out.getJSONArray("layers").getJSONObject(0).getJSONObject("paint").getInt("background-opacity"));
        org.json.JSONArray line = out.getJSONArray("layers").getJSONObject(1).getJSONObject("paint").getJSONArray("line-color");
        assertTrue(red(line.getString(4)) > 200);   // black became light
        assertTrue(red(line.getString(6)) < 40);    // white became dark
        assertEquals(10, line.getInt(5));           // the zoom stop is untouched
    }
}
