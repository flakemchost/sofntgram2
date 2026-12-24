package com.sofnt.messenger.profile.localdata;

import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import com.sofnt.messenger.profile.SofntPhone;
import org.telegram.messenger.ApplicationLoader;
import java.util.ArrayList;
import java.util.List;

/** One registry per installation. Owners are Telegram ids, never reusable slot indices. */
public final class NumberBook extends SQLiteOpenHelper {
    private static class Holder { static final NumberBook INSTANCE = new NumberBook(); }
    public static NumberBook get() { return Holder.INSTANCE; }
    private NumberBook() { super(ApplicationLoader.applicationContext,"sofnt_numbers.db",null,1); }

    static final String NUMBERS = "CREATE TABLE numbers(k TEXT PRIMARY KEY NOT NULL,label TEXT NOT NULL,owner INTEGER NOT NULL CHECK(owner>0),bound INTEGER CHECK(bound IS NULL OR bound=owner),main INTEGER NOT NULL DEFAULT 0 CHECK(main=0 OR (main=1 AND bound IS NOT NULL)))";
    static final String INDEX = "CREATE UNIQUE INDEX one_main ON numbers(bound) WHERE main=1";
    static final String HISTORY = "CREATE TABLE ledger(seq INTEGER PRIMARY KEY,k TEXT NOT NULL,previous INTEGER,next INTEGER,stamp INTEGER NOT NULL)";
    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL(NUMBERS);
        db.execSQL(INDEX);
        db.execSQL(HISTORY);
        db.execSQL("CREATE INDEX by_owner ON numbers(owner)");
    }
    @Override public void onUpgrade(SQLiteDatabase db,int from,int to) {
        throw new IllegalStateException("Missing migration");
    }

    public enum Action { ADD, BIND, UNBIND, PRIMARY, RESET, TRANSFER, REMOVE }
    public static final class Entry {
        public final String label;
        public final long owner;
        public final boolean bound, main;
        Entry(Cursor c) {
            label=c.getString(0);
            owner=c.getLong(1);
            bound=!c.isNull(2);
            main=c.getInt(3)==1;
        }
    }

    private static final String SELECT = "SELECT label,owner,bound,main FROM numbers WHERE ";
    private static Entry find(SQLiteDatabase db,String key) {
        try (Cursor c=db.rawQuery(SELECT+"k=?",new String[]{key})) {
            return c.moveToFirst() ? new Entry(c) : null;
        }
    }
    public Entry search(String input) {
        String label=SofntPhone.normalize(input);
        if (label==null) return null;
        Entry row=find(getReadableDatabase(),SofntPhone.digits(label));
        return row!=null && row.bound ? row : null;
    }
    public List<Entry> list(long viewer,long target) {
        ArrayList<Entry> rows=new ArrayList<>();
        String where=viewer==target ? "owner=?" : "bound=?";
        try (Cursor c=getReadableDatabase().rawQuery(SELECT+where+" ORDER BY main DESC,rowid",new String[]{String.valueOf(target)})) {
            while(c.moveToNext()) rows.add(new Entry(c));
        }
        return rows;
    }
    /** Public subset in insertion order. Never use the owner's private list here. */
    public List<String> additional(long target, String displayed) {
        List<String> result = new ArrayList<>();
        if (target <= 0) return result;
        String current = SofntPhone.digits(displayed);
        for (Entry entry : list(0, target)) {
            String label = SofntPhone.fromStored(entry.label);
            if (entry.bound && !entry.main && label != null && !current.equals(SofntPhone.digits(label)))
                result.add(label);
        }
        return result;
    }

    public String firstBound(long target) {
        try (Cursor c=getReadableDatabase().rawQuery(
                "SELECT label FROM numbers WHERE bound=? ORDER BY main DESC,rowid LIMIT 1",
                new String[]{String.valueOf(target)})) {
            return c.moveToFirst() ? SofntPhone.fromStored(c.getString(0)) : null;
        }
    }

    public String primary(long target) {
        try (Cursor c=getReadableDatabase().rawQuery("SELECT label FROM numbers WHERE bound=? AND main=1",new String[]{String.valueOf(target)})) {
            return c.moveToFirst() ? SofntPhone.fromStored(c.getString(0)) : null;
        }
    }

    static final String ADD = "INSERT INTO numbers(k,label,owner,bound) VALUES(?,?,?,?)";
    static final String CLEAR = "UPDATE numbers SET main=0 WHERE owner=? AND main=1";
    static final String CHOOSE = "UPDATE numbers SET main=1 WHERE k=? AND owner=? AND bound=owner";
    static final String LINK = "UPDATE numbers SET bound=owner WHERE k=? AND owner=?";
    static final String UNLINK = "UPDATE numbers SET bound=NULL,main=0 WHERE k=? AND owner=?";
    static final String GIVE = "UPDATE numbers SET owner=?,bound=NULL,main=0 WHERE k=? AND owner=?";
    static final String DROP = "DELETE FROM numbers WHERE k=? AND owner=?";
    static final String LOG = "INSERT INTO ledger(k,previous,next,stamp) VALUES(?,?,?,?)";

    public boolean change(long actor, Action action, String input, long recipient) {
        String label=SofntPhone.normalize(input);
        if (actor<=0 || label==null) return false;
        String key=SofntPhone.digits(label);
        SQLiteDatabase db=getWritableDatabase();
        db.beginTransaction();
        try {
            Entry old=find(db,key);
            if (action==Action.ADD ? old!=null : old==null || old.owner!=actor) return false;
            Object[] args={key,actor};
            switch(action) {
                case ADD: db.execSQL(ADD,new Object[]{key,label,actor,actor}); break;
                case BIND: db.execSQL(LINK,args); break;
                case UNBIND: db.execSQL(UNLINK,args); break;
                case PRIMARY:
                    if (!old.bound) return false;
                    db.execSQL(CLEAR,new Object[]{actor});
                    db.execSQL(CHOOSE,args);
                    break;
                case RESET:
                    if (!old.main) return false;
                    db.execSQL(CLEAR,new Object[]{actor});
                    break;
                case TRANSFER:
                    if (recipient<=0 || recipient==actor) return false;
                    db.execSQL(GIVE,new Object[]{recipient,key,actor});
                    break;
                case REMOVE: db.execSQL(DROP,args); break;
            }
            if (action==Action.ADD || action==Action.REMOVE || action==Action.TRANSFER) {
                Long before=old==null ? null : Long.valueOf(actor);
                Long after=action==Action.REMOVE ? null : Long.valueOf(action==Action.ADD ? actor : recipient);
                db.execSQL(LOG,new Object[]{key,before,after,System.currentTimeMillis()});
            }
            db.setTransactionSuccessful();
            return true;
        } finally { db.endTransaction(); }
    }
}
