package com.sumit.galla;

import android.content.*;
import android.database.Cursor;
import android.database.sqlite.*;
import java.util.*;

/** Everything stays in this file on the phone. They leave only when the person links another phone, and then locked. */
final class Store extends SQLiteOpenHelper {
    private static Store me;
    static synchronized Store get(Context c) { if (me == null) me = new Store(c.getApplicationContext()); return me; }
    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("galla", Context.MODE_PRIVATE); }

    private Store(Context c) { super(c, "galla.db", null, 2); }
    @Override public void onCreate(SQLiteDatabase d) {
        d.execSQL("CREATE TABLE pay(id INTEGER PRIMARY KEY AUTOINCREMENT,paise INTEGER,time INTEGER,payer TEXT,app TEXT,pkg TEXT,ref TEXT,sources TEXT,test INTEGER)");
        d.execSQL("CREATE INDEX pt ON pay(time)");
        d.execSQL("CREATE TABLE qr(id INTEGER PRIMARY KEY AUTOINCREMENT,label TEXT,link TEXT)");
        d.execSQL("CREATE TABLE skip(id INTEGER PRIMARY KEY AUTOINCREMENT,time INTEGER,app TEXT,txt TEXT,why TEXT)");
        onUpgrade(d, 1, 2);
    }
    @Override public void onUpgrade(SQLiteDatabase d, int a, int b) { d.execSQL("CREATE TABLE IF NOT EXISTS outq(id INTEGER PRIMARY KEY AUTOINCREMENT,topic TEXT,body TEXT,time INTEGER)"); }

    private static long addQr(SQLiteDatabase d, String label, String link) {
        ContentValues v = new ContentValues(); v.put("label", label); v.put("link", link); return d.insert("qr", null, v);
    }
    void addQr(String label, String link) { addQr(getWritableDatabase(), label, link); }
    void delete(String table, long id) { getWritableDatabase().delete(table, "id=?", new String[]{"" + id}); }

    /** @return true when this is a payment not seen before */
    synchronized boolean record(Ledger.Pay in, String source) {
        SQLiteDatabase d = getWritableDatabase();
        List<Ledger.Pay> recent = pays("time>" + (in.time - 24 * 3600000L), "time ASC,id ASC", 1000);
        Ledger.Pay same = Ledger.sameAs(recent, in, source);
        ContentValues v = new ContentValues();
        if (same != null) {
            if (!Ledger.has(same, source)) v.put("sources", same.sources + "\n" + source);
            if (same.ref.length() == 0) v.put("ref", in.ref);
            if (in.payer.length() > 0 && (same.payer.length() == 0 || same.payer.contains("@"))) v.put("payer", in.payer);
            if (v.size() > 0) d.update("pay", v, "id=?", new String[]{"" + same.id});
            return false;
        }
        v.put("paise", in.paise); v.put("time", in.time); v.put("payer", in.payer); v.put("app", in.app); v.put("pkg", in.pkg);
        v.put("ref", in.ref); v.put("sources", source); v.put("test", in.kind);
        in.id = d.insert("pay", null, v);
        return true;
    }
    List<Ledger.Pay> pays(String where, String order, int limit) {
        List<Ledger.Pay> l = new ArrayList<Ledger.Pay>();
        Cursor c = getReadableDatabase().rawQuery("SELECT id,paise,time,payer,app,pkg,ref,sources,test FROM pay WHERE " + where + " ORDER BY " + order + " LIMIT " + limit, null);
        try {
            while (c.moveToNext()) {
                Ledger.Pay p = new Ledger.Pay();
                p.id = c.getLong(0); p.paise = c.getLong(1); p.time = c.getLong(2); p.payer = c.getString(3); p.app = c.getString(4);
                p.pkg = c.getString(5); p.ref = c.getString(6); p.sources = c.getString(7); p.kind = c.getInt(8); l.add(p);
            }
        } finally { c.close(); }
        return l;
    }
    long[] sum(long from, long to) {
        Cursor c = getReadableDatabase().rawQuery("SELECT IFNULL(SUM(paise),0),COUNT(*) FROM pay WHERE test=0 AND time>=" + from + " AND time<" + to, null);
        try { c.moveToFirst(); return new long[]{c.getLong(0), c.getLong(1)}; } finally { c.close(); }
    }
    void skipped(String app, String txt, String why) {
        ContentValues v = new ContentValues();
        v.put("time", System.currentTimeMillis()); v.put("app", app); v.put("txt", txt.length() > 300 ? txt.substring(0, 300) : txt); v.put("why", why);
        SQLiteDatabase d = getWritableDatabase(); d.insert("skip", null, v);
        d.execSQL("DELETE FROM skip WHERE id NOT IN (SELECT id FROM skip ORDER BY id DESC LIMIT 30)");
    }
    void queue(String topic, String body) {
        ContentValues v = new ContentValues(); v.put("topic", topic); v.put("body", body); v.put("time", System.currentTimeMillis()); getWritableDatabase().insert("outq", null, v);
    }
    String[] nextQueued() {
        getWritableDatabase().delete("outq", "time<" + (System.currentTimeMillis() - 2 * 24 * 3600000L), null);
        List<String[]> l = rows("SELECT id,topic,body FROM outq ORDER BY id LIMIT 1"); return l.isEmpty() ? null : l.get(0);
    }
    List<String[]> rows(String sql) {
        List<String[]> l = new ArrayList<String[]>(); Cursor c = getReadableDatabase().rawQuery(sql, null);
        try { while (c.moveToNext()) { String[] r = new String[c.getColumnCount()]; for (int i = 0; i < r.length; i++) r[i] = c.getString(i); l.add(r); } } finally { c.close(); }
        return l;
    }
}
