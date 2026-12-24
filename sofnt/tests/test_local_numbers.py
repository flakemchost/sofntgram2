"""Run the production NumberBook against SQLite using a tiny host bridge (JDK 17+)."""
import sqlite3
import subprocess
from pathlib import Path
from tempfile import TemporaryDirectory

root = Path(__file__).resolve().parents[2]
src = root/'overlay/TMessagesProj/src/main/java/com/sofnt/messenger'
bridge = r'''
package android.database.sqlite;
import java.io.*;
import java.util.*;
import android.database.Cursor;
public class SQLiteDatabase {
    static Scanner in=new Scanner(System.in);
    boolean ok;
    String run(String sql,Object[] args) {
        System.out.print(sql);
        for(Object a:args) System.out.print("\t"+(a==null?"NULL":a));
        System.out.println();
        String reply=in.nextLine();
        if(reply.equals("ERR")) throw new IllegalStateException();
        return reply;
    }
    public void execSQL(String sql,Object... args) { run(sql,args); }
    public Cursor rawQuery(String sql,String[] args) { return new Cursor(run(sql,args)); }
    public void beginTransaction() {ok=false; execSQL("BEGIN");}
    public void setTransactionSuccessful() {ok=true;}
    public void endTransaction() {execSQL(ok?"COMMIT":"ROLLBACK");}
}
'''
cursor = r'''
package android.database;
public class Cursor implements AutoCloseable {
    int i=-1;
    String[] rows;
    public Cursor(String s) {rows=s.isEmpty()?new String[0]:s.split("~");}
    public boolean moveToFirst(){return moveToNext();}
    public boolean moveToNext(){return ++i<rows.length;}
    public String getString(int n){return rows[i].split("\t")[n];}
    public int getInt(int n){return Integer.parseInt(getString(n));}
    public long getLong(int n){return Long.parseLong(getString(n));}
    public boolean isNull(int n){return getString(n).equals("NULL");}
    public void close(){}
}
'''
helper = '''
package android.database.sqlite;
public class SQLiteOpenHelper {
    SQLiteDatabase db=new SQLiteDatabase();
    public SQLiteOpenHelper(Object c,String name,Object f,int v){}
    public SQLiteDatabase getReadableDatabase(){return db;}
    public SQLiteDatabase getWritableDatabase(){return db;}
    public void onCreate(SQLiteDatabase db){}
    public void onUpgrade(SQLiteDatabase db,int a,int b){}
}
'''
test = '''
import com.sofnt.messenger.profile.localdata.NumberBook;
import static com.sofnt.messenger.profile.localdata.NumberBook.Action.*;
public class Run {
    public static void main(String[] args) {
        NumberBook b=NumberBook.get();
        b.onCreate(b.getWritableDatabase());
        String x="+2000 0",y="+7 777 123 45 67",z="+888 0000 00 00";
        assert !b.change(1,ADD,"bad",0);
        assert b.change(1,ADD,x,0);
        assert b.change(1,ADD,y,0);
        assert b.change(1,ADD,z,0);
        assert !b.change(2,ADD,"(200)00",0);
        assert b.search("20000").label.equals(x);
        assert b.search("7(777)123-45-67").owner==1;
        assert b.list(1,1).size()==3;
        assert b.firstBound(1).equals(x);
        assert b.additional(1,"+2(000)0").equals(java.util.List.of(y,z));
        assert b.additional(1,"+10000").equals(java.util.List.of(x,y,z));
        assert b.additional(3,x).isEmpty();
        assert b.change(1,PRIMARY,x,0);
        assert b.change(1,PRIMARY,y,0);
        assert b.primary(1).equals(y);
        assert b.firstBound(1).equals(y);
        assert b.additional(1,y).equals(java.util.List.of(x,z));
        assert b.change(1,UNBIND,y,0);
        assert b.primary(1)==null && b.search(y)==null;
        assert b.additional(1,x).equals(java.util.List.of(z));
        assert b.list(2,1).size()==2 && b.list(1,1).size()==3;
        assert !b.change(1,PRIMARY,y,0);
        assert !b.change(2,REMOVE,y,0);
        assert b.change(1,BIND,y,0);
        assert b.change(1,PRIMARY,y,0);
        assert !b.change(2,TRANSFER,y,3);
        assert !b.change(1,TRANSFER,y,1);
        b.getWritableDatabase().execSQL("FAIL_NEXT_LOG");
        try {b.change(1,TRANSFER,y,2); throw new AssertionError();}
        catch(IllegalStateException expected){}
        assert b.primary(1).equals(y);
        assert b.change(1,TRANSFER,y,2);
        assert b.primary(1)==null && b.search(y)==null;
        assert b.additional(1,x).equals(java.util.List.of(z));
        assert !b.change(1,BIND,y,0);
        assert b.change(2,BIND,y,0);
        assert b.change(2,PRIMARY,y,0);
        assert b.change(1,REMOVE,z,0);
        assert b.change(2,ADD,"12345",0);
        assert b.search("+12345").label.equals("+12345");
        b.getWritableDatabase().execSQL("REOPEN");
        assert b.primary(2).equals(y) && b.search(y).owner==2;
        assert b.additional(2,y).equals(java.util.List.of("+12345"));
        assert b.additional(1,x).isEmpty();
        assert b.change(2,RESET,y,0) && b.primary(2)==null;
        assert b.search(z)==null;
    }
}
'''
def test_numbers():
    with TemporaryDirectory() as tmp:
        path = Path(tmp)
        files = dict(SQLiteDatabase=bridge,Cursor=cursor,SQLiteOpenHelper=helper,
            ApplicationLoader='package org.telegram.messenger; public class ApplicationLoader {public static Object applicationContext;}',
            Run=test)
        for name, data in files.items():
            (path/(name+'.java')).write_text(data)
        subprocess.run(['java','-m','jdk.compiler/com.sun.tools.javac.Main','-d',tmp,
                        *path.glob('*.java'),src/'profile/SofntPhone.java',src/'profile/localdata/NumberBook.java'],check=True)
        db=sqlite3.connect(path/'test.db',isolation_level=None)
        fail=False
        with subprocess.Popen(['java','-ea','-cp',tmp,'Run'],stdin=subprocess.PIPE,stdout=subprocess.PIPE,text=True) as p:
            for line in p.stdout:
                sql,*args=line.rstrip('\n').split('\t')
                reply=''
                if sql=='REOPEN':
                    db.close()
                    db=sqlite3.connect(path/'test.db',isolation_level=None)
                elif sql=='FAIL_NEXT_LOG':
                    fail=True
                elif fail and sql.startswith('INSERT INTO ledger'):
                    fail=False
                    reply='ERR'
                else:
                    rows=db.execute(sql,[None if a=='NULL' else a for a in args])
                    reply='~'.join('\t'.join('NULL' if v is None else str(v) for v in row) for row in rows)
                print(reply,file=p.stdin,flush=True)
            assert p.wait()==0
        assert db.execute('SELECT previous,next FROM ledger ORDER BY seq').fetchall()==[(None,1)]*3+[(1,2),(1,None),(None,2)]
        assert db.execute('PRAGMA integrity_check').fetchone()==('ok',)
        db.close()
if __name__=='__main__':
    test_numbers()
    print('Local registry and ledger OK')
