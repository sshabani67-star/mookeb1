package ir.dispatch.groups;

import android.app.*;
import android.os.Bundle;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.content.ContentValues;
import android.content.Intent;
import android.net.Uri;
import android.graphics.Typeface;
import android.view.*;
import android.widget.*;
import android.util.Xml;

import org.xmlpull.v1.XmlPullParser;

import java.io.*;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

public class MainActivity extends Activity {
    SQLiteDatabase db;
    LinearLayout root, content;
    EditText groupName, memberFirst, memberLast, memberProvince, memberPhone, weekDate;
    Spinner groupSpinner, groupOne, groupTwo;
    TextView summary;

    static final int PICK_XLSX = 2026;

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
        TextView t = new TextView(this);
        t.setText(s); t.setTextSize(size); t.setTextColor(0xff202124);
        t.setPadding(0,dp(8),0,dp(8)); return t;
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
        root = new LinearLayout(this); root.setOrientation(1);
        root.setPadding(dp(16),dp(16),dp(16),dp(24));
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        scroll.addView(root); setContentView(scroll);

        TextView title = text("مدیریت گروه‌های اعزامی",22);
        title.setTypeface(null,Typeface.BOLD); root.addView(title);

        root.addView(text("ثبت گروه ثابت",18));
        groupName = edit("نام گروه"); root.addView(groupName);
        root.addView(button("ثبت گروه", () -> {
            String n=groupName.getText().toString().trim();
            if(n.isEmpty()){ msg("نام گروه را وارد کنید"); return; }
            ContentValues v=new ContentValues(); v.put("name",n);
            db.insert("groups_tbl",null,v); groupName.setText(""); refresh();
        }));

        root.addView(text("افزودن عضو به گروه",18));
        groupSpinner = new Spinner(this); root.addView(groupSpinner);
        memberFirst=edit("نام"); root.addView(memberFirst);
        memberLast=edit("نام خانوادگی"); root.addView(memberLast);
        memberProvince=edit("استان"); root.addView(memberProvince);
        memberPhone=edit("شماره تماس"); root.addView(memberPhone);
        root.addView(button("ثبت عضو", () -> addMember()));

        root.addView(text("ورود اطلاعات از فایل Excel",18));
        root.addView(text("فایل باید XLSX باشد؛ ردیف اول عنوان ستون‌ها و ستون‌ها به ترتیب نام گروه، نام، نام خانوادگی، استان، شماره تماس باشند.",13));
        root.addView(button("انتخاب فایل Excel و ورود اطلاعات", () -> chooseExcel()));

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

    void chooseExcel() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        startActivityForResult(i, PICK_XLSX);
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == PICK_XLSX && resultCode == RESULT_OK && data != null) {
            Uri uri = data.getData();
            if (uri == null) { msg("فایل انتخاب نشد"); return; }
            try {
                int flags = data.getFlags() & (Intent.FLAG_GRANT_READ_URI_PERMISSION);
                getContentResolver().takePersistableUriPermission(uri, flags);
            } catch (Exception ignored) {}
            try {
                int imported = importXlsx(uri);
                refresh();
                msg("ورود اطلاعات انجام شد. تعداد اعضای جدید: " + imported);
            } catch (Exception e) {
                msg("خطا در خواندن فایل Excel: " + e.getMessage());
            }
        }
    }

    int importXlsx(Uri uri) throws Exception {
        HashMap<String, byte[]> entries = new HashMap<>();
        try (InputStream in = getContentResolver().openInputStream(uri);
             ZipInputStream zip = new ZipInputStream(in)) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                String name = entry.getName();
                if ("xl/worksheets/sheet1.xml".equals(name) || "xl/sharedStrings.xml".equals(name)) {
                    ByteArrayOutputStream out = new ByteArrayOutputStream();
                    byte[] buf = new byte[8192]; int n;
                    while ((n = zip.read(buf)) > 0) out.write(buf,0,n);
                    entries.put(name,out.toByteArray());
                }
                zip.closeEntry();
            }
        }
        byte[] sheet = entries.get("xl/worksheets/sheet1.xml");
        if (sheet == null) throw new Exception("برگه اول فایل پیدا نشد");
        List<String> shared = parseSharedStrings(entries.get("xl/sharedStrings.xml"));
        List<List<String>> rows = parseSheet(sheet, shared);
        if (rows.size() < 2) throw new Exception("اطلاعاتی برای ورود پیدا نشد");

        int imported = 0;
        db.beginTransaction();
        try {
            for (int r=1; r<rows.size(); r++) {
                List<String> row = rows.get(r);
                String gn = cell(row,0), first=cell(row,1), last=cell(row,2);
                String province=cell(row,3), phone=cell(row,4);
                if (gn.isEmpty() && first.isEmpty() && last.isEmpty()) continue;
                if (gn.isEmpty() || first.isEmpty() || last.isEmpty() || province.isEmpty())
                    throw new Exception("ردیف " + (r+1) + ": نام گروه، نام، نام خانوادگی و استان لازم است");

                int gid = findOrCreateGroup(gn);
                Cursor countCursor = db.rawQuery("SELECT COUNT(*) FROM members WHERE group_id=?",
                        new String[]{String.valueOf(gid)});
                countCursor.moveToFirst(); int count=countCursor.getInt(0); countCursor.close();

                Cursor duplicate = db.rawQuery(
                    "SELECT COUNT(*) FROM members WHERE group_id=? AND first_name=? AND last_name=? AND province=? AND phone=?",
                    new String[]{String.valueOf(gid),first,last,province,phone});
                duplicate.moveToFirst(); boolean exists=duplicate.getInt(0)>0; duplicate.close();
                if (exists) continue;
                if (count >= 8) throw new Exception("ظرفیت گروه «" + gn + "» بیشتر از ۸ نفر می‌شود. ورود لغو شد.");
                ContentValues v=new ContentValues();
                v.put("group_id",gid); v.put("first_name",first); v.put("last_name",last);
                v.put("province",province); v.put("phone",phone);
                db.insertOrThrow("members",null,v); imported++;
            }
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
        return imported;
    }

    int findOrCreateGroup(String name) {
        Cursor c=db.rawQuery("SELECT id FROM groups_tbl WHERE name=? LIMIT 1",new String[]{name});
        if (c.moveToFirst()) { int id=c.getInt(0); c.close(); return id; }
        c.close();
        ContentValues v=new ContentValues(); v.put("name",name);
        return (int)db.insertOrThrow("groups_tbl",null,v);
    }

    String cell(List<String> row, int index) {
        return index < row.size() && row.get(index) != null ? row.get(index).trim() : "";
    }

    List<String> parseSharedStrings(byte[] xml) throws Exception {
        List<String> result = new ArrayList<>();
        if (xml == null) return result;
        XmlPullParser p=Xml.newPullParser();
        p.setInput(new ByteArrayInputStream(xml),"UTF-8");
        StringBuilder current=null; int event;
        while ((event=p.next()) != XmlPullParser.END_DOCUMENT) {
            if (event==XmlPullParser.START_TAG && "si".equals(p.getName())) current=new StringBuilder();
            else if (event==XmlPullParser.START_TAG && "t".equals(p.getName()) && current!=null) {
                current.append(p.nextText());
            } else if (event==XmlPullParser.END_TAG && "si".equals(p.getName()) && current!=null) {
                result.add(current.toString()); current=null;
            }
        }
        return result;
    }

    List<List<String>> parseSheet(byte[] xml, List<String> shared) throws Exception {
        List<List<String>> rows=new ArrayList<>();
        XmlPullParser p=Xml.newPullParser();
        p.setInput(new ByteArrayInputStream(xml),"UTF-8");
        List<String> row=null; String cellType=null; String value=null; int column=0; int event;
        while ((event=p.next()) != XmlPullParser.END_DOCUMENT) {
            if (event==XmlPullParser.START_TAG && "row".equals(p.getName())) row=new ArrayList<>();
            else if (event==XmlPullParser.START_TAG && "c".equals(p.getName()) && row!=null) {
                String ref=p.getAttributeValue(null,"r");
                cellType=p.getAttributeValue(null,"t"); column=columnIndex(ref); value="";
            } else if (event==XmlPullParser.START_TAG && "v".equals(p.getName()) && row!=null) {
                value=p.nextText();
            } else if (event==XmlPullParser.START_TAG && "t".equals(p.getName()) && row!=null && "inlineStr".equals(cellType)) {
                value=p.nextText();
            } else if (event==XmlPullParser.END_TAG && "c".equals(p.getName()) && row!=null) {
                String resolved=value==null?"":value;
                if ("s".equals(cellType)) {
                    try { int idx=Integer.parseInt(resolved); resolved=idx>=0 && idx<shared.size()?shared.get(idx):""; }
                    catch(Exception ignored) { resolved=""; }
                }
                while(row.size()<=column) row.add("");
                row.set(column,resolved); cellType=null; value=null;
            } else if (event==XmlPullParser.END_TAG && "row".equals(p.getName()) && row!=null) {
                rows.add(row); row=null;
            }
        }
        return rows;
    }

    int columnIndex(String ref) {
        if (ref==null) return 0;
        int n=0;
        for (int i=0;i<ref.length();i++) {
            char ch=ref.charAt(i);
            if (ch>='A' && ch<='Z') n=n*26+(ch-'A'+1);
            else if (ch>='a' && ch<='z') n=n*26+(ch-'a'+1);
            else break;
        }
        return Math.max(0,n-1);
    }

    class G {
        int id; String name;
        G(int i,String n){id=i;name=n;}
        public String toString(){return name;}
    }

    ArrayList<G> groups() {
        ArrayList<G> a=new ArrayList<>();
        Cursor c=db.rawQuery("SELECT id,name FROM groups_tbl ORDER BY name",null);
        while(c.moveToNext()) a.add(new G(c.getInt(0),c.getString(1)));
        c.close(); return a;
    }

    void fill(Spinner s, ArrayList<G> a) {
        ArrayAdapter<G> ad=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,a);
        ad.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item); s.setAdapter(ad);
    }

    void refresh() {
        ArrayList<G> gs=groups();
        fill(groupSpinner,gs); fill(groupOne,new ArrayList<>(gs)); fill(groupTwo,new ArrayList<>(gs));
        StringBuilder out=new StringBuilder();
        for(G g:gs) {
            Cursor c=db.rawQuery("SELECT COUNT(*) FROM members WHERE group_id=?",new String[]{""+g.id});
            c.moveToFirst(); int count=c.getInt(0); c.close();
            out.append("گروه ").append(g.name).append(": ").append(count)
               .append(" نفر از ۸ نفر؛ ظرفیت خالی: ").append(Math.max(0,8-count)).append("\n");
            Cursor m=db.rawQuery("SELECT first_name,last_name,province,phone FROM members WHERE group_id=? ORDER BY last_name",
                    new String[]{""+g.id});
            while(m.moveToNext()) out.append("  • ").append(m.getString(0)).append(" ")
                .append(m.getString(1)).append(" — ").append(m.getString(2)).append(" — ")
                .append(m.getString(3)).append("\n");
            m.close();
        }
        Cursor sc=db.rawQuery("SELECT week,g1,g2 FROM schedules ORDER BY week DESC",null);
        out.append("\nبرنامه‌های ثبت‌شده:\n");
        while(sc.moveToNext()) {
            String w=sc.getString(0); int a=sc.getInt(1), b=sc.getInt(2);
            out.append(w).append(": ").append(groupName(a)).append(" و ").append(groupName(b)).append("\n");
        }
        sc.close();
        summary.setText(out.length()==0?"هنوز گروهی ثبت نشده است.":out.toString());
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
        Cursor c=db.rawQuery("SELECT COUNT(*) FROM members WHERE group_id=?",new String[]{""+g.id});
        c.moveToFirst(); int n=c.getInt(0); c.close();
        if(n>=8){msg("ظرفیت پیش‌فرض گروه ۸ نفر است");return;}
        ContentValues v=new ContentValues();
        v.put("group_id",g.id); v.put("first_name",f); v.put("last_name",l);
        v.put("province",p); v.put("phone",ph);
        db.insert("members",null,v);
        memberFirst.setText("");memberLast.setText("");memberProvince.setText("");memberPhone.setText("");
        refresh();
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
