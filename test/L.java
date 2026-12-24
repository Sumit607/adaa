import com.sumit.galla.*;import java.nio.file.*;
public class L{public static void main(String[] a)throws Exception{Rules.now=new Rules(new String(Files.readAllBytes(Paths.get("rules.txt")),"UTF-8"));
 for(String l:Files.readAllLines(Paths.get(a[0]))){Parser.Result p=Parser.parse("",l.replace(" / ","\n"));System.out.println((p.ok?"HEARD "+p.paise/100.0+" '"+p.payer+"'":"skip ["+p.why+"]")+" :: "+l);}}}
