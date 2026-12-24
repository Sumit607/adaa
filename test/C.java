import com.sumit.galla.*;import java.nio.file.*;
public class C{public static void main(String[] a)throws Exception{Rules.now=new Rules(new String(Files.readAllBytes(Paths.get("rules.txt")),"UTF-8"));
 int inOk=0,in=0,noOk=0,no=0;for(String r:new String(Files.readAllBytes(Paths.get(a[0])),"UTF-8").split("\u001e")){String[] f=r.split("\u001f",-1);if(f.length<5)continue;
  Parser.Result p=Parser.parse("",f[3]);boolean want=f[0].equals("INCOME")||f[0].equals("CREDIT_IN");long amt=new java.math.BigDecimal(f[1]).movePointRight(2).longValue();
  if(want){in++;if(p.ok&&p.paise==amt)inOk++;else System.out.println("MISS "+f[4]+" want "+f[1]+" got "+p.paise+" ["+p.why+"] "+f[3].replace("\n"," / "));}
  else{no++;if(!p.ok)noOk++;else System.out.println("FALSE "+f[0]+" "+f[4]+" got "+p.paise+" "+f[3].replace("\n"," / "));}}
 System.out.println("received heard "+inOk+"/"+in+"   others ignored "+noOk+"/"+no);}}
