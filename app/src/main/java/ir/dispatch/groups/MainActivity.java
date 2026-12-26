package ir.dispatch.groups;

import android.app.*;
import android.os.Bundle;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.content.ContentValues;
import android.graphics.Typeface;
import android.view.*;
import android.widget.*;
import java.util.*;

public class MainActivity extends Activity {
    SQLiteDatabase db;
    LinearLayout root, content;
    EditText groupName, memberFirst, memberLast, memberProvince, memberPhone, weekDate;
    Spinner groupSpinner, groupOne, groupTwo;
    TextView summary;

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        db = openOrCreateDatabase("dispatch.db", MODE_PRIVATE, null);
        db.execSQL("CREATE TABLE IF NOT EXISTS groups_tbl(id INTEGER PRIMARY KEY AUTOINCREMENT,name TEXT)");
        db.execSQL("CREATE TABLE IF NOT EXISTS members(id INTEGER PRIMARY KEY AUTOINCREMENT,group_id INTEGER,first_name TEXT,last_name TEXT,province TEXT,phone TEXT)");
        db.execSQL("CREATE TABLE IF NOT EXISTS schedules(id INTEGER PRIMARY KEY AUTOINCREMENT,week TEXT,g1 INTEGER,g2 INTEGER)");
        buildUi();
    }

    int dp(int x) { return (int)(x * getResources().getDisplayMetrics().density); }
    TextView text(String s, int size) {
        TextView t = new TextView(this); t.setText(s); t.setTextSize(size);
        t.setTextColor(0xff202124); t.setPadding(0,dp(8),0,dp(8)); return t;
    }
    EditText edit(String hint) {
        EditText e = new EditText(this); e.setHint(hint); e.setSingleLine(true);
        e.setTextSize(15); e.setPadding(dp(10),0,dp(10),0); return e;
    }
    Button button(String s, Runnable r) {
        Button b = new Button(this); b.setText(s); b.setOnClickListener(v -> r.run()); return b;
    }
    void buildUi() {
        ScrollView scroll = new ScrollView(this);
        root = new LinearLayout(this); root.setOrientation(1); root.setPadding(dp(16),dp(16),dp(16),dp(24));
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        scroll.addView(root); setContentView(scroll);
        TextView title = text("مدیریت گروه‌های اعزامی",22); title.setTypeface(null,Typeface.BOLD); root.addView(title);
        root.addView(text("ثبت گروه ثابت",18));
        groupName = edit("نام گروه"); root.addView(groupName);
        root.addView(button("ثبت گروه", () -> {
            String n=groupName.getText().toString().trim();
            if(n.isEmpty()){ msg("نام گروه را وارد کنید"); return; }
            ContentValues v=new ContentValues(); v.put("name",n); db.insert("groups_tbl",null,v);
            groupName.setText(""); refresh();
        }));
        root.addView(text("افزودن عضو به گروه",18));
        groupSpinner = new Spinner(this); root.addView(groupSpinner);
        memberFirst=edit("نام"); root.addView(memberFirst);
        memberLast=edit("نام خانوادگی"); root.addView(memberLast);
        memberProvince=edit("استان"); root.addView(memberProvince);
        memberPhone=edit("شماره تماس"); root.addView(memberPhone);
        root.addView(button("ثبت عضو", () -> addMember()));
        root.addView(text("برنامه هفتگی (دقیقاً دو گروه)",18));
        weekDate=edit("تاریخ هفته به شکل 2026-12-26"); root.addView(weekDate);
        groupOne=new Spinner(this); root.addView(groupOne);
        groupTwo=new Spinner(this); root.addView(groupTwo);
        root.addView(button("ثبت برنامه هفته", () -> saveSchedule()));
        root.addView(text("وضعیت گروه‌ها و اعزام‌ها",18));
        summary=text("",14); root.addView(summary);
        root.addView(button("به‌روزرسانی اطلاعات", () -> refresh()));
        refresh();
    }
    class G { int id; String name; G(int i,String n){id=i;name=n;} public String toString(){return name;} }
    ArrayList<G> groups() {
        ArrayList<G> a=new ArrayList<>(); Cursor c=db.rawQuery("SELECT id,name FROM groups_tbl ORDER BY name",null);
        while(c.moveToNext()) a.add(new G(c.getInt(0),c.getString(1))); c.close(); return a;
    }
    void fill(Spinner s, ArrayList<G> a) {
        ArrayAdapter<G> ad=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,a);
        ad.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item); s.setAdapter(ad);
    }
    void refresh() {
        ArrayList<G> gs=groups(); fill(groupSpinner,gs); fill(groupOne,new ArrayList<>(gs)); fill(groupTwo,new ArrayList<>(gs));
        StringBuilder out=new StringBuilder();
        for(G g:gs) {
            Cursor c=db.rawQuery("SELECT COUNT(*) FROM members WHERE group_id=?",new String[]{""+g.id}); c.moveToFirst();
            int count=c.getInt(0); c.close();
            out.append("گروه ").append(g.name).append(": ").append(count).append(" نفر از ۸ نفر؛ ظرفیت خالی: ").append(Math.max(0,8-count)).append("\n");
            Cursor m=db.rawQuery("SELECT first_name,last_name,province,phone FROM members WHERE group_id=? ORDER BY last_name",new String[]{""+g.id});
            while(m.moveToNext()) out.append("  • ").append(m.getString(0)).append(" ").append(m.getString(1)).append(" — ").append(m.getString(2)).append(" — ").append(m.getString(3)).append("\n");
            m.close();
        }
        Cursor sc=db.rawQuery("SELECT week,g1,g2 FROM schedules ORDER BY week DESC",null);
        out.append("\nبرنامه‌های ثبت‌شده:\n");
        while(sc.moveToNext()) {
            String w=sc.getString(0); int a=sc.getInt(1), b=sc.getInt(2);
            out.append(w).append(": ").append(groupName(a)).append(" و ").append(groupName(b)).append("\n");
        }
        sc.close(); summary.setText(out.length()==0?"هنوز گروهی ثبت نشده است.":out.toString());
    }
    String groupName(int id) {
        Cursor c=db.rawQuery("SELECT name FROM groups_tbl WHERE id=?",new String[]{""+id});
        String n=c.moveToFirst()?c.getString(0):"گروه حذف‌شده"; c.close(); return n;
    }
    void addMember() {
        if(groupSpinner.getSelectedItem()==null){msg("ابتدا گروه بسازید");return;}
        String f=memberFirst.getText().toString().trim(), l=memberLast.getText().toString().trim();
        String p=memberProvince.getText().toString().trim(), ph=memberPhone.getText().toString().trim();
        if(f.isEmpty()||l.isEmpty()||p.isEmpty()){msg("نام، نام خانوادگی و استان الزامی است");return;}
        G g=(G)groupSpinner.getSelectedItem();
        Cursor c=db.rawQuery("SELECT COUNT(*) FROM members WHERE group_id=?",new String[]{""+g.id}); c.moveToFirst(); int n=c.getInt(0); c.close();
        if(n>=8){msg("ظرفیت پیش‌فرض گروه ۸ نفر است");return;}
        ContentValues v=new ContentValues(); v.put("group_id",g.id); v.put("first_name",f); v.put("last_name",l); v.put("province",p); v.put("phone",ph);
        db.insert("members",null,v); memberFirst.setText("");memberLast.setText("");memberProvince.setText("");memberPhone.setText("");refresh();
    }
    void saveSchedule() {
        if(groupOne.getSelectedItem()==null||groupTwo.getSelectedItem()==null){msg("ابتدا دست‌کم دو گروه بسازید");return;}
        G a=(G)groupOne.getSelectedItem(), b=(G)groupTwo.getSelectedItem();
        if(a.id==b.id){msg("برای هر هفته باید دو گروه متفاوت انتخاب شوند");return;}
        String w=weekDate.getText().toString().trim();
        if(!w.matches("\\d{4}-\\d{2}-\\d{2}")){msg("تاریخ را به شکل YYYY-MM-DD وارد کنید");return;}
        ContentValues v=new ContentValues();v.put("week",w);v.put("g1",a.id);v.put("g2",b.id);
        db.insert("schedules",null,v);weekDate.setText("");refresh();msg("برنامه هفته ثبت شد");
    }
    void msg(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
}
