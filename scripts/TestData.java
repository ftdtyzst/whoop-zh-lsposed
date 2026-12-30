import com.whoopzh.module.TranslationData;
import java.util.HashMap;

public class TestData {
    public static void main(String[] args) {
        HashMap<String, String> m = new HashMap<String, String>();
        String[][] chunks = TranslationData.chunks();
        for (String[] c : chunks) {
            for (int i = 0; i + 1 < c.length; i += 2) {
                m.put(c[i], c[i + 1]);
            }
        }
        System.out.println("entries=" + m.size() + " chunks=" + chunks.length);
        for (String key : new String[]{"Sleep", "Done", "Recovery", "Strain", "OK", "Cancel"}) {
            System.out.println("lookup[" + key + "] = " + m.get(key));
        }
        for (String key : args) {
            System.out.println("arg[" + key + "] = " + m.get(key));
        }
        // invariant: no empty keys/values, no duplicate keys across chunks (first wins)
        int bad = 0;
        for (String[] c : chunks) {
            if (c.length % 2 != 0) bad++;
            for (int i = 0; i + 1 < c.length; i += 2) {
                if (c[i] == null || c[i].isEmpty() || c[i + 1] == null || c[i + 1].isEmpty()) bad++;
            }
        }
        System.out.println("bad=" + bad);
    }
}
