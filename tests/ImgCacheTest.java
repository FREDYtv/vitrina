package app.vitrina;
import java.io.*; import java.nio.file.*;
public class ImgCacheTest {
  static void eq(String n, Object a, Object b){ if(!String.valueOf(a).equals(String.valueOf(b))) throw new RuntimeException("FAIL "+n+": "+a+" != "+b); System.out.println("ok  "+n+" = "+a); }
  public static void main(String[] x) throws Exception {
    // Скриншот 1080x2400 в рамку 512x896 (cover): масштаб = max(512/1080, 896/2400)=0.474 -> 512x1137
    eq("shot 1080x2400", java.util.Arrays.toString(ImgMath.target(1080,2400,512,896,true)), "[512, 1138]");
    // Иконка 1024x1024 в 320x320
    eq("icon 1024", java.util.Arrays.toString(ImgMath.target(1024,1024,320,320,true)), "[320, 320]");
    // Маленькая иконка 128 не увеличивается
    eq("icon 128 no upscale", java.util.Arrays.toString(ImgMath.target(128,128,320,320,true)), "[128, 128]");
    // Ландшафтный скриншот 2400x1080 в рамку 512x896 (cover): нужна высота 896 -> 1991x896
    eq("landscape cover", java.util.Arrays.toString(ImgMath.target(2400,1080,512,896,true)), "[1991, 896]");
    // Просмотр: 1080x2400 вписать в 1440x2880 -> без увеличения
    eq("full fit", java.util.Arrays.toString(ImgMath.target(1080,2400,1440,2880,false)), "[1080, 2400]");
    // inSampleSize: 1080x2400 -> 512x1137 : 1080/2=540>=512 и 2400/2=1200>=1137 -> 2; дальше 270<512 -> стоп
    eq("sample", ImgMath.sample(1080,2400,512,1138), 2);
    eq("sample big", ImgMath.sample(4000,4000,320,320), 8);

    // Очистка кэша: 30 файлов по 100 КБ, лимит 2 МБ
    File d = Files.createTempDirectory("img").toFile();
    long base = System.currentTimeMillis() - 100000;
    for (int i=0;i<30;i++){ File f=new File(d,"f"+i+".w"); try(FileOutputStream o=new FileOutputStream(f)){ o.write(new byte[100*1024]); } f.setLastModified(base+i*1000L); }
    new File(d,"legacy0123abcd").createNewFile();                       // старый формат — должен удалиться
    File oldTmp=new File(d,"a.w.5.tmp"); oldTmp.createNewFile(); oldTmp.setLastModified(System.currentTimeMillis()-7200000L);   // зависший tmp
    File newTmp=new File(d,"b.w.6.tmp"); newTmp.createNewFile();       // свежий tmp — остаётся
    eq("size before", CacheTrim.size(d)/1024, 3000);
    CacheTrim.trim(d, 2L*1024*1024);
    long left = CacheTrim.size(d);
    eq("size <= 80% лимита", left <= (long)(2L*1024*1024*0.8), true);
    eq("oldest removed", new File(d,"f0.w").exists(), false);
    eq("newest kept", new File(d,"f29.w").exists(), true);
    eq("legacy removed", new File(d,"legacy0123abcd").exists(), false);
    eq("stale tmp removed", oldTmp.exists(), false);
    eq("fresh tmp kept", newTmp.exists(), true);
    // под лимитом ничего не удаляется
    int before = d.listFiles().length; CacheTrim.trim(d, 100L*1024*1024); eq("no trim under limit", d.listFiles().length, before);
    System.out.println("ALL PASSED");
  }
}
