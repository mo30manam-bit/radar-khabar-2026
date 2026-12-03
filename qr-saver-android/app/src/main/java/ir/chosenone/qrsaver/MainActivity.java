package ir.chosenone.qrsaver;

import android.app.*;
import android.os.*;
import android.content.*;
import android.database.*;
import android.database.sqlite.*;
import android.graphics.*;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.provider.OpenableColumns;
import android.view.*;
import android.widget.*;
import android.text.*;
import android.graphics.drawable.GradientDrawable;
import java.io.*;
import java.util.*;
import com.google.zxing.*;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.integration.android.IntentIntegrator;
import com.google.zxing.integration.android.IntentResult;

public class MainActivity extends Activity {
    DB db; LinearLayout list; EditText search; long replaceId=-1;
    final int bg=0xff101827, panel=0xff1d2a3d, ink=0xffedf3fb, muted=0xff9aabc0, blue=0xff68a8ff;

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        db=new DB(this);
        build();
    }
    GradientDrawable rounded(int color,int r){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(r);return d;}
    TextView label(String s,int size,int color){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setGravity(Gravity.RIGHT);return t;}
    Button btn(String s){Button b=new Button(this);b.setText(s);b.setTextColor(ink);b.setTextSize(14);b.setAllCaps(false);b.setBackground(rounded(panel,22));return b;}
    void build(){
        LinearLayout page=new LinearLayout(this);page.setOrientation(1);page.setPadding(18,20,18,16);page.setBackgroundColor(bg);
        TextView title=label("کیوآر من",28,ink);title.setTypeface(null,1);page.addView(title);
        page.addView(label("آرشیو شخصی کدهای QR • ذخیره روی همین گوشی",13,muted));
        Button scan=btn("＋  اسکن QR با دوربین");scan.setOnClickListener(v->startScan());page.addView(scan);
        Button image=btn("▧  خواندن QR از تصویر");image.setOnClickListener(v->pickImage());page.addView(image);
        Button folder=btn("▤  واردکردن پوشه تصاویر");folder.setOnClickListener(v->pickFolder());page.addView(folder);
        search=new EditText(this);search.setSingleLine(true);search.setTextColor(ink);search.setHintTextColor(muted);search.setHint("جست‌وجو در نام، محتوا یا پوشه");search.setPadding(14,8,14,8);search.setBackground(rounded(panel,16));page.addView(search);
        ScrollView scroll=new ScrollView(this);list=new LinearLayout(this);list.setOrientation(1);list.setPadding(0,14,0,0);scroll.addView(list);page.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int a){}public void onTextChanged(CharSequence s,int st,int before,int count){refresh();}public void afterTextChanged(Editable e){}});
        setContentView(page);refresh();
    }
    void startScan(){
        IntentIntegrator i=new IntentIntegrator(this);i.setDesiredBarcodeFormats(IntentIntegrator.QR_CODE);i.setPrompt("کد QR را مقابل دوربین بگیرید");i.setBeepEnabled(false);i.setOrientationLocked(false);i.initiateScan();
    }
    @Override protected void onActivityResult(int requestCode,int resultCode,Intent data){
        super.onActivityResult(requestCode,resultCode,data);
        IntentResult result=IntentIntegrator.parseActivityResult(requestCode,resultCode,data);
        if(result!=null && result.getContents()!=null) { acceptValue(result.getContents()); return; }
        if(resultCode==RESULT_OK && data!=null && data.getData()!=null) {
            if(requestCode==10) importImage(data.getData(),"");
            else if(requestCode==11) importTree(data.getData());
        }
    }
    void acceptValue(String value){
        if(replaceId>=0){db.replaceValue(replaceId,value);replaceId=-1;refresh();toast("QR جایگزین شد؛ نام و پوشه حفظ شدند");return;}
        EditText name=new EditText(this);name.setSingleLine(true);name.setHint("نام دلخواه QR");
        new AlertDialog.Builder(this).setTitle("ذخیره QR").setMessage(value).setView(name).setNegativeButton("انصراف",null).setPositiveButton("ذخیره",(d,w)->{String n=name.getText().toString().trim();if(n.isEmpty())n="QR "+System.currentTimeMillis();db.add(n,value,"");refresh();toast("QR ذخیره شد");}).show();
    }
    void pickImage(){Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("image/*");i.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,10);}
    void pickFolder(){Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);startActivityForResult(i,11);}
    @Override protected void onActivityResult(int req,int res,Intent data, boolean unused) { }
    void importImage(Uri uri,String folder){
        try(InputStream in=getContentResolver().openInputStream(uri)){
            Bitmap b=BitmapFactory.decodeStream(in);if(b==null)throw new Exception();
            int w=b.getWidth(),h=b.getHeight();int[] px=new int[w*h];b.getPixels(px,0,w,0,0,w,h);
            Result r=new MultiFormatReader().decode(new BinaryBitmap(new HybridBinarizer(new RGBLuminanceSource(w,h,px))));
            String n=displayName(uri);if(n.lastIndexOf('.')>0)n=n.substring(0,n.lastIndexOf('.'));
            db.add(n,r.getText(),folder);refresh();toast("وارد شد: "+n);
        }catch(Exception e){toast("QR قابل خواندن در تصویر پیدا نشد");}
    }
    String displayName(Uri u){String n="QR";try(Cursor c=getContentResolver().query(u,null,null,null,null)){if(c!=null&&c.moveToFirst()){int x=c.getColumnIndex(OpenableColumns.DISPLAY_NAME);if(x>=0)n=c.getString(x);}}catch(Exception e){}return n;}
    void importTree(Uri tree){
        getContentResolver().takePersistableUriPermission(tree,Intent.FLAG_GRANT_READ_URI_PERMISSION);
        int n=walk(tree,DocumentsContract.getTreeDocumentId(tree),"");refresh();toast(n+" تصویر QR وارد شد");
    }
    int walk(Uri tree,String docId,String parent){
        int count=0;Uri children=DocumentsContract.buildChildDocumentsUriUsingTree(tree,docId);
        try(Cursor c=getContentResolver().query(children,new String[]{DocumentsContract.Document.COLUMN_DOCUMENT_ID,DocumentsContract.Document.COLUMN_DISPLAY_NAME,DocumentsContract.Document.COLUMN_MIME_TYPE},null,null,null)){
            while(c!=null&&c.moveToNext()){
                String id=c.getString(0),name=c.getString(1),mime=c.getString(2);
                if(DocumentsContract.Document.MIME_TYPE_DIR.equals(mime))count+=walk(tree,id,parent.isEmpty()?name:parent+"/"+name);
                else if(mime!=null&&mime.startsWith("image/")){int before=db.count();Uri u=DocumentsContract.buildDocumentUriUsingTree(tree,id);importImage(u,parent);if(db.count()>before)count++;}
            }
        }catch(Exception e){ }
        return count;
    }
    void refresh(){
        if(list==null)return;list.removeAllViews();Cursor c=db.search(search==null?"":search.getText().toString());
        if(c.getCount()==0)list.addView(label("هنوز کدی ذخیره نشده است.",15,muted));
        while(c.moveToNext()){
            long id=c.getLong(0);String name=c.getString(1),value=c.getString(2),folder=c.getString(3);
            LinearLayout card=new LinearLayout(this);card.setOrientation(1);card.setPadding(14,12,14,12);card.setBackground(rounded(panel,18));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=10;list.addView(card,lp);
            TextView nm=label(name,17,ink);nm.setTypeface(null,1);card.addView(nm);
            if(!folder.isEmpty())card.addView(label("پوشه: "+folder,12,muted));
            TextView val=label(value,12,muted);val.setMaxLines(2);card.addView(val);
            LinearLayout actions=new LinearLayout(this);actions.setGravity(Gravity.RIGHT);
            Button copy=small("کپی");copy.setOnClickListener(v->{((android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("QR",value));toast("کپی شد");});actions.addView(copy);
            Button rep=small("جایگزینی");rep.setOnClickListener(v->new AlertDialog.Builder(this).setMessage("QR جدید را اسکن کن؛ نام و پوشه قبلی حفظ می‌شوند.").setNegativeButton("انصراف",null).setPositiveButton("شروع اسکن",(d,w)->{replaceId=id;startScan();}).show());actions.addView(rep);
            Button del=small("حذف");del.setOnClickListener(v->new AlertDialog.Builder(this).setMessage("این QR حذف شود؟").setNegativeButton("انصراف",null).setPositiveButton("حذف",(d,w)->{db.delete(id);refresh();}).show());actions.addView(del);
            card.addView(actions);
        }c.close();
    }
    Button small(String s){Button b=new Button(this);b.setText(s);b.setTextSize(11);b.setTextColor(blue);b.setAllCaps(false);b.setBackgroundColor(0x00000000);return b;}
    void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    static class DB extends SQLiteOpenHelper{
        DB(Context c){super(c,"qrsaver.db",null,1);}
        public void onCreate(SQLiteDatabase d){d.execSQL("CREATE TABLE qr(id INTEGER PRIMARY KEY AUTOINCREMENT,name TEXT NOT NULL,value TEXT NOT NULL,folder TEXT NOT NULL DEFAULT '')");}
        public void onUpgrade(SQLiteDatabase d,int oldV,int newV){}
        void add(String n,String v,String f){ContentValues x=new ContentValues();x.put("name",n);x.put("value",v);x.put("folder",f);getWritableDatabase().insert("qr",null,x);}
        void replaceValue(long id,String v){ContentValues x=new ContentValues();x.put("value",v);getWritableDatabase().update("qr",x,"id=?",new String[]{String.valueOf(id)});}
        void delete(long id){getWritableDatabase().delete("qr","id=?",new String[]{String.valueOf(id)});}
        Cursor search(String q){return getReadableDatabase().rawQuery("SELECT id,name,value,folder FROM qr WHERE name LIKE ? OR value LIKE ? OR folder LIKE ? ORDER BY id DESC",new String[]{"%"+q+"%","%"+q+"%","%"+q+"%"});}
        int count(){Cursor c=getReadableDatabase().rawQuery("SELECT COUNT(*) FROM qr",null);c.moveToFirst();int n=c.getInt(0);c.close();return n;}
    }
}