package ir.dispatch.groups;

import android.app.Activity;
import android.os.Bundle;
import android.content.Intent;
import android.net.Uri;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.content.ContentValues;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.Xml;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import org.xmlpull.v1.XmlPullParser;
import java.io.*;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

public class MainActivity extends Activity {
    private SQLiteDatabase db;
    private LinearLayout root, tableRows;
    private TextView totalText;
    private static final int PICK_XLSX = 1207;
    private static final int GREEN_ROW = 0xffe2f0d9;
    private static final int YELLOW_ROW = 0xfffff2cc;
    private static final int HEADER = 0xff244a3a;
    private static final int INK = 0xff20352b;
    private static final int BORDER = 0xffcbd8cf;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        db = openOrCreateDatabase("dispatch.db", MODE_PRIVATE, null);
        // Keep all legacy tables intact; imported dispatch rows are stored separately.
        db.execSQL("CREATE TABLE IF NOT EXISTS dispatch_records (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, dispatch_date TEXT, group_name TEXT," +
                "province TEXT, person_name TEXT, phone TEXT, imported_at INTEGER)");
        buildScreen();
        loadRows();
    }

    private int dp(float v) { return (int)(v * getResources().getDisplayMetrics().density + .5f); }

    private GradientDrawable shape(int color, int stroke) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color); d.setCornerRadius(dp(8));
        if (stroke != 0) d.setStroke(dp(1), stroke);
        return d;
    }

    private TextView label(String value, int size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(value); t.setTextSize(size); t.setTextColor(color);
        t.setGravity(Gravity.CENTER); t.setPadding(dp(4),dp(8),dp(4),dp(8));
        if (bold) t.setTypeface(null, Typeface.BOLD);
        return t;
    }

    private Button action(String title, Runnable run) {
        Button b = new Button(this); b.setText(title); b.setTextColor(Color.WHITE);
        b.setAllCaps(false); b.setBackground(shape(HEADER,0));
        b.setOnClickListener(v -> run.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(50));
        lp.bottomMargin = dp(10); b.setLayoutParams(lp); return b;
    }

    private void buildScreen() {
        ScrollView scroll = new ScrollView(this);
        root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(14),dp(16),dp(14),dp(24));
        root.setBackgroundColor(0xfff3f6f2);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        scroll.addView(root); setContentView(scroll);

        TextView title = label("سامانه مدیریت اعزام گروه‌ها",22,HEADER,true);
        title.setBackground(shape(0xffe2eee5,0)); root.addView(title);
        TextView sub = label("سوابق اعزام بر اساس فایل اکسل",13,0xff607568,false);
        root.addView(sub);

        root.addView(action("فراخوانی فایل Excel", this::chooseExcel));
        totalText = label("تعداد سوابق: ۰",14,INK,true);
        totalText.setGravity(Gravity.RIGHT); root.addView(totalText);

        HorizontalScrollView horizontal = new HorizontalScrollView(this);
        horizontal.setFillViewport(false);
        tableRows = new LinearLayout(this); tableRows.setOrientation(LinearLayout.VERTICAL);
        tableRows.setMinimumWidth(dp(620));
        horizontal.addView(tableRows); root.addView(horizontal);
        TextView note = label("هر ردیف یک سابقه مستقل اعزام است. رکوردهای تکراری نیز ثبت می‌شوند.",12,0xff607568,false);
        note.setGravity(Gravity.RIGHT); root.addView(note);
    }

    private void chooseExcel() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        startActivityForResult(i,PICK_XLSX);
    }

    @Override protected void onActivityResult(int requestCode,int resultCode,Intent data) {
        super.onActivityResult(requestCode,resultCode,data);
        if (requestCode==PICK_XLSX && resultCode==RESULT_OK && data!=null && data.getData()!=null) {
            Uri uri=data.getData();
            try {
                int flags=data.getFlags() & Intent.FLAG_GRANT_READ_URI_PERMISSION;
                getContentResolver().takePersistableUriPermission(uri,flags);
            } catch(Exception ignored) {}
            try {
                int count=readWorkbook(uri);
                loadRows();
                toast(count+" ردیف جدید به سوابق اضافه شد.");
            } catch(Exception e) {
                toast("خطا در خواندن اکسل: "+e.getMessage());
            }
        }
    }

    private int readWorkbook(Uri uri) throws Exception {
        HashMap<String,byte[]> files=new HashMap<>();
        InputStream input=getContentResolver().openInputStream(uri);
        if(input==null) throw new Exception("فایل قابل خواندن نیست");
        try(ZipInputStream zip=new ZipInputStream(input)) {
            ZipEntry en;
            while((en=zip.getNextEntry())!=null) {
                String n=en.getName();
                if(n.equals("xl/worksheets/sheet1.xml") || n.equals("xl/sharedStrings.xml")) {
                    ByteArrayOutputStream out=new ByteArrayOutputStream();
                    byte[] buf=new byte[8192]; int len;
                    while((len=zip.read(buf))>0) out.write(buf,0,len);
                    files.put(n,out.toByteArray());
                }
                zip.closeEntry();
            }
        }
        byte[] sheet=files.get("xl/worksheets/sheet1.xml");
        if(sheet==null) throw new Exception("برگه اول اکسل پیدا نشد");
        List<String> shared=parseShared(files.get("xl/sharedStrings.xml"));
        List<List<String>> rows=parseRows(sheet,shared);
        if(rows.isEmpty()) throw new Exception("فایل خالی است");
        List<String> heads=rows.get(0);
        String[] expected={"تاریخ","نام گروه","استان","نفرات","شماره تماس"};
        for(int c=0;c<5;c++) {
            if(c>=heads.size() || !expected[c].equals(normalize(heads.get(c))))
                throw new Exception("عنوان ستون "+(c+1)+" باید «"+expected[c]+"» باشد");
        }

        int inserted=0;
        db.beginTransaction();
        try {
            for(int r=1;r<rows.size();r++) {
                List<String> row=rows.get(r);
                String date=get(row,0), group=get(row,1), province=get(row,2),
                        person=get(row,3), phone=get(row,4);
                if(date.isEmpty()&&group.isEmpty()&&province.isEmpty()&&person.isEmpty()&&phone.isEmpty()) continue;
                if(date.isEmpty()||group.isEmpty()||province.isEmpty()||person.isEmpty())
                    throw new Exception("اطلاعات ضروری در ردیف "+(r+1)+" ناقص است");
                ContentValues v=new ContentValues();
                v.put("dispatch_date",date); v.put("group_name",group);
                v.put("province",province); v.put("person_name",person); v.put("phone",phone);
                v.put("imported_at",System.currentTimeMillis());
                db.insertOrThrow("dispatch_records",null,v);
                inserted++;
            }
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
        return inserted;
    }

    private String normalize(String s) { return s==null?"":s.trim().replace("ي","ی").replace("ك","ک"); }
    private String get(List<String> r,int i) { return i<r.size() && r.get(i)!=null ? r.get(i).trim() : ""; }

    private List<String> parseShared(byte[] data) throws Exception {
        ArrayList<String> out=new ArrayList<>();
        if(data==null) return out;
        XmlPullParser p=Xml.newPullParser(); p.setInput(new ByteArrayInputStream(data),"UTF-8");
        StringBuilder text=null; int ev;
        while((ev=p.next())!=XmlPullParser.END_DOCUMENT) {
            if(ev==XmlPullParser.START_TAG && p.getName().equals("si")) text=new StringBuilder();
            else if(ev==XmlPullParser.START_TAG && p.getName().equals("t") && text!=null) text.append(p.nextText());
            else if(ev==XmlPullParser.END_TAG && p.getName().equals("si") && text!=null) { out.add(text.toString()); text=null; }
        }
        return out;
    }

    private List<List<String>> parseRows(byte[] data,List<String> shared) throws Exception {
        ArrayList<List<String>> rows=new ArrayList<>();
        XmlPullParser p=Xml.newPullParser(); p.setInput(new ByteArrayInputStream(data),"UTF-8");
        ArrayList<String> row=null; String type=null,value=""; int col=0,ev;
        while((ev=p.next())!=XmlPullParser.END_DOCUMENT) {
            if(ev==XmlPullParser.START_TAG && p.getName().equals("row")) row=new ArrayList<>();
            else if(ev==XmlPullParser.START_TAG && p.getName().equals("c") && row!=null) {
                col=column(p.getAttributeValue(null,"r")); type=p.getAttributeValue(null,"t"); value="";
            } else if(ev==XmlPullParser.START_TAG && p.getName().equals("v") && row!=null) value=p.nextText();
            else if(ev==XmlPullParser.START_TAG && p.getName().equals("t") && row!=null && "inlineStr".equals(type)) value=p.nextText();
            else if(ev==XmlPullParser.END_TAG && p.getName().equals("c") && row!=null) {
                String val=value;
                if("s".equals(type)) { try { int x=Integer.parseInt(value); val=shared.get(x); } catch(Exception ignored) { val=""; } }
                while(row.size()<=col) row.add("");
                row.set(col,val); type=null;
            } else if(ev==XmlPullParser.END_TAG && p.getName().equals("row") && row!=null) { rows.add(row); row=null; }
        }
        return rows;
    }

    private int column(String ref) {
        int n=0; if(ref==null) return 0;
        for(int i=0;i<ref.length();i++) { char c=ref.charAt(i); if(c>='A'&&c<='Z') n=n*26+c-'A'+1; else break; }
        return Math.max(0,n-1);
    }

    private void loadRows() {
        tableRows.removeAllViews();
        String[] headers={"تاریخ","نام گروه","استان","نفرات","شماره تماس"};
        int[] widths={dp(100),dp(150),dp(100),dp(150),dp(130)};
        addTableRow(headers,widths,HEADER,Color.WHITE,true);
        Cursor c=db.rawQuery("SELECT dispatch_date,group_name,province,person_name,phone FROM dispatch_records ORDER BY id",null);
        int count=0;
        while(c.moveToNext()) {
            String[] vals={c.getString(0),c.getString(1),c.getString(2),c.getString(3),c.getString(4)};
            addTableRow(vals,widths,(count%2==0?GREEN_ROW:YELLOW_ROW),INK,false); count++;
        }
        c.close();
        totalText.setText("تعداد سوابق ثبت‌شده: "+count);
        if(count==0) {
            TextView empty=label("هنوز سابقه‌ای ثبت نشده است؛ فایل Excel را فراخوانی کنید.",13,INK,false);
            tableRows.addView(empty);
        }
    }

    private void addTableRow(String[] values,int[] widths,int bg,int fg,boolean header) {
        LinearLayout row=new LinearLayout(this); row.setOrientation(LinearLayout.HORIZONTAL);
        row.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        for(int i=0;i<values.length;i++) {
            TextView cell=label(values[i]==null?"":values[i],header?13:12,fg,header);
            cell.setBackground(shape(bg,BORDER));
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(widths[i],dp(header?48:44));
            lp.setMargins(dp(1),dp(1),dp(1),dp(1)); row.addView(cell,lp);
        }
        tableRows.addView(row);
    }

    private void toast(String s) { Toast.makeText(this,s,Toast.LENGTH_LONG).show(); }
}
