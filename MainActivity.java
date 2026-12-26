package ir.dispatch.groups;

import android.app.*;
import android.os.Bundle;
import android.graphics.Typeface;
import android.view.*;
import android.widget.*;
import android.database.Cursor;
import android.database.sqlite.*;
import android.content.*;
import java.util.*;

public class MainActivity extends Activity {
    DB db; LinearLayout page; TextView summary;
    int pad = 18;
    public void onCreate(Bundle b) { super.onCreate(b); db = new DB(this); showHome(); }

    TextView text(String s, int size, boolean bold) {
        TextView t = new TextView(this); t.setText(s); t.setTextSize(size);
        t.setTextColor(0xff17212b); if(bold)t.setTypeface(null, Typeface.BOLD);
        t.setPadding(0,8,0,8); t.setGravity(Gravity.RIGHT); return t;
    }
    Button button(String s, Runnable r) {
        Button b = new Button(this); b.setText(s); b.setOnClickListener(v -> r.run()); return b;
    }
    void base(String title) {
        ScrollView sc = new ScrollView(this); page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL); page.setPadding(pad,pad,pad,pad);
        page.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        sc.addView(page); setContentView(sc);
        page.addView(text(title,23,true));
    }
    void showHome() {
        base("مدیریت گروه‌های اعزامی");
        page.addView(text("برنامه هفتگی و ظرفیت گروه‌ها",14,false));
        page.addView(button("＋ ثبت گروه جدید", this::addGroup));
        page.addView(button("＋ افزودن عضو به گروه", this::addMember));
        page.addView(button("＋ ثبت برنامه هفتگی (دو گروه)", this::addWeek));
        page.addView(button("فهرست گروه‌ها و اعضا", this::showGroups));
        page.addView(button("برنامه هفته‌های آینده", this::showWeeks));
        page.addView(text("سه هفته پیش‌رو",18,true));
        Cursor c = db.getReadableDatabase().rawQuery(
            "SELECT w.start_date,w.end_date,g1.name,g2.name,"+
            "(SELECT COUNT(*) FROM members m WHERE m.group_id=g1._id),"+
            "(SELECT COUNT(*) FROM members m WHERE m.group_id=g2._id) "+
            "FROM weeks w LEFT JOIN groups_tbl g1 ON g1._id=w.group1_id "+
            "LEFT JOIN groups_tbl g2 ON g2._id=w.group2_id ORDER BY w.start_date LIMIT 3", null);
        int n=0;
        while(c.moveToNext()) {
            n++; int a=c.getInt(4), z=c.getInt(5);
            page.addView(text("هفته "+n+" | "+c.getString(0)+" تا "+c.getString(1),16,true));
            page.addView(text("گروه اول: "+safe(c.getString(2))+" — "+a+" نفر، جای خالی: "+Math.max(0,8-a),14,false));
            page.addView(text("گروه دوم: "+safe(c.getString(3))+" — "+z+" نفر، جای خالی: "+Math.max(0,8-z),14,false));
            page.addView(text("مجموع: "+(a+z)+" از ۱۶ نفر | ظرفیت خالی: "+(16-a-z),14,true));
            page.addView(text("────────────────────────",12,false));
        }
        c.close();
        if(n==0) page.addView(text("هنوز برنامه‌ای ثبت نشده است.",14,false));
        page.addView(text("اطلاعات این نسخه روی همین گوشی ذخیره می‌شود.",12,false));
    }
    String safe(String s){ return s==null?"تعیین نشده":s; }
    EditText edit(String hint) { EditText e=new EditText(this); e.setHint(hint); e.setSingleLine(true); e.setTextSize(16); return e; }
    void addGroup() {
        LinearLayout l=new LinearLayout(this); l.setOrientation(1);
        EditText name=edit("نام گروه"); l.addView(name);
        new AlertDialog.Builder(this).setTitle("ثبت گروه ثابت").setView(l)
        .setPositiveButton("ذخیره",(d,w)->{ if(name.getText().length()>0){ ContentValues v=new ContentValues();v.put("name",name.getText().toString());v.put("capacity",8);db.getWritableDatabase().insert("groups_tbl",null,v);showHome();}})
        .setNegativeButton("انصراف",null).show();
    }
    void addMember() {
        List<String> names=new ArrayList<>(); List<Integer> ids=new ArrayList<>();
        Cursor c=db.getReadableDatabase().rawQuery("SELECT _id,name FROM groups_tbl ORDER BY name",null);
        while(c.moveToNext()){ids.add(c.getInt(0));names.add(c.getString(1));} c.close();
        if(ids.isEmpty()){toast("ابتدا یک گروه بسازید.");return;}
        LinearLayout l=new LinearLayout(this);l.setOrientation(1);
        EditText first=edit("نام"); EditText last=edit("نام خانوادگی"); EditText province=edit("استان"); EditText phone=edit("شماره تماس");
        Spinner sp=new Spinner(this);sp.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,names));
        l.addView(first);l.addView(last);l.addView(province);l.addView(phone);l.addView(text("گروه ثابت",14,true));l.addView(sp);
        new AlertDialog.Builder(this).setTitle("افزودن عضو").setView(l)
        .setPositiveButton("ذخیره",(d,w)->{if(first.getText().length()>0&&last.getText().length()>0){
            ContentValues v=new ContentValues();v.put("first_name",first.getText().toString());v.put("last_name",last.getText().toString());
            v.put("province",province.getText().toString());v.put("phone",phone.getText().toString());v.put("group_id",ids.get(sp.getSelectedItemPosition()));
            db.getWritableDatabase().insert("members",null,v);showHome();}})
        .setNegativeButton("انصراف",null).show();
    }
    void addWeek() {
        List<String> names=new ArrayList<>();List<Integer> ids=new ArrayList<>();
        Cursor c=db.getReadableDatabase().rawQuery("SELECT _id,name FROM groups_tbl ORDER BY name",null);
        while(c.moveToNext()){ids.add(c.getInt(0));names.add(c.getString(1));}c.close();
        if(ids.size()<2){toast("برای برنامه هفتگی حداقل دو گروه بسازید.");return;}
        LinearLayout l=new LinearLayout(this);l.setOrientation(1);
        EditText start=edit("تاریخ شروع (مثلاً 2027-01-04)");EditText end=edit("تاریخ پایان (مثلاً 2027-01-10)");
        Spinner a=new Spinner(this),b=new Spinner(this);
        ArrayAdapter<String> ad=new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,names);a.setAdapter(ad);b.setAdapter(ad);
        l.addView(start);l.addView(end);l.addView(text("گروه اول",14,true));l.addView(a);l.addView(text("گروه دوم",14,true));l.addView(b);
        new AlertDialog.Builder(this).setTitle("ثبت برنامه هفتگی").setView(l)
        .setPositiveButton("ذخیره",(d,w)->{
            if(start.getText().length()==0||end.getText().length()==0){toast("تاریخ شروع و پایان را وارد کنید.");return;}
            int x=ids.get(a.getSelectedItemPosition()),y=ids.get(b.getSelectedItemPosition());
            if(x==y){toast("دو گروه باید متفاوت باشند.");return;}
            ContentValues v=new ContentValues();v.put("start_date",start.getText().toString());v.put("end_date",end.getText().toString());v.put("group1_id",x);v.put("group2_id",y);
            db.getWritableDatabase().insert("weeks",null,v);showHome();
        }).setNegativeButton("انصراف",null).show();
    }
    void showGroups() {
        base("گروه‌ها و اعضا");
        Cursor c=db.getReadableDatabase().rawQuery("SELECT _id,name FROM groups_tbl ORDER BY name",null);
        while(c.moveToNext()){
            int id=c.getInt(0);page.addView(text(c.getString(1),18,true));
            Cursor m=db.getReadableDatabase().rawQuery("SELECT first_name,last_name,province,phone FROM members WHERE group_id=? ORDER BY last_name",new String[]{""+id});
            int count=0;while(m.moveToNext()){count++;page.addView(text("• "+m.getString(0)+" "+m.getString(1)+" | "+m.getString(2)+" | "+m.getString(3),14,false));}
            m.close();page.addView(text("تعداد اعضا: "+count+" از ۸ نفر",13,true));
        } c.close();page.addView(button("بازگشت",this::showHome));
    }
    void showWeeks() {
        base("برنامه هفتگی");
        Cursor c=db.getReadableDatabase().rawQuery("SELECT w.start_date,w.end_date,g1.name,g2.name FROM weeks w LEFT JOIN groups_tbl g1 ON g1._id=w.group1_id LEFT JOIN groups_tbl g2 ON g2._id=w.group2_id ORDER BY w.start_date",null);
        while(c.moveToNext()){page.addView(text(c.getString(0)+" تا "+c.getString(1),17,true));page.addView(text("گروه اول: "+safe(c.getString(2))+" | گروه دوم: "+safe(c.getString(3)),14,false));}
        c.close();page.addView(button("بازگشت",this::showHome));
    }
    void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}

    static class DB extends SQLiteOpenHelper {
        DB(Context c){super(c,"dispatch.db",null,1);}
        public void onCreate(SQLiteDatabase d){
            d.execSQL("CREATE TABLE groups_tbl(_id INTEGER PRIMARY KEY AUTOINCREMENT,name TEXT NOT NULL,capacity INTEGER DEFAULT 8)");
            d.execSQL("CREATE TABLE members(_id INTEGER PRIMARY KEY AUTOINCREMENT,first_name TEXT,last_name TEXT,province TEXT,phone TEXT,group_id INTEGER NOT NULL)");
            d.execSQL("CREATE TABLE weeks(_id INTEGER PRIMARY KEY AUTOINCREMENT,start_date TEXT NOT NULL,end_date TEXT NOT NULL,group1_id INTEGER NOT NULL,group2_id INTEGER NOT NULL)");
        }
        public void onUpgrade(SQLiteDatabase d,int oldV,int newV){}
    }
}
