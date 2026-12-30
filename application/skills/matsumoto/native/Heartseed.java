package app.vivy.android;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * An offline, fixed-schema transport for explicit preferences. Never a grant or
 * proof of the sender's identity. Run on a worker thread. An empty passphrase
 * selects the public checksummed form, which detects corruption only.
 *
 * Big endian: HSEED, format, suite, learning method, proof version, lens version.
 * Suite 0 appends SHA-256(header || payload). Suite 1 adds salt[16], nonce[12],
 * then AES-GCM(payload) including its 16-byte tag, authenticating the whole header.
 * Payload: i32 round, choice/feedback/voteCount bytes, votes (i32 round,
 * i64 epochMillis, choice byte), proof and lens (i32 count, digest[32] if nonempty).
 * Format 2 adds four closed project settings. No free text, source identifiers or permissions.
 */
public final class Heartseed {
    private Heartseed() {}
    public static final int MAX_BYTES = 1024;
    private static final int HEADER = 10, MAX_VOTES = 48, KDF_ROUNDS = 600_000;
    private static final byte[] MAGIC = {'H','S','E','E','D'};
    private static final String[] CHOICES = {"","A","B","C"};
    private static final String[] FEEDBACK = {"","good","revise"};
    private static final String[] FIELDS = {"units","clock","layout","style"};
    private static final String[][] OPTIONS = {
        {"","metric","imperial"}, {"","12h","24h"}, {"","prose","list","table"}, {"","brief","plain","detailed"}
    };

    static JSONObject settings(JSONObject state) throws Exception {
        JSONObject result=new JSONObject(), preferences=state.optJSONObject("preferences");
        for (int i=0;i<FIELDS.length;i++) {
            boolean style=FIELDS[i].equals("style");
            JSONObject row=style ? state.optJSONObject("communication") :
                    preferences==null ? null : preferences.optJSONObject(FIELDS[i]);
            if (row==null || row.optInt("revision")<1) continue;
            byte value=code(row,style?"mode":"value",OPTIONS[i]);
            require(value!=0);
            result.put(FIELDS[i],OPTIONS[i][value]);
        }
        return result;
    }

    private static final String HEX = "0123456789abcdef";

    private static void require(boolean ok) {
        if (!ok) throw new IllegalArgumentException("Invalid Heartseed");
    }

    private static boolean encrypted(String pass) {
        if (pass == null || pass.isEmpty()) return false;
        require(pass.length() <= 1024 && StandardCharsets.UTF_8.newEncoder().canEncode(pass));
        return true;
    }

    // No coercion of numeric strings, booleans or fractional numbers by org.json.
    private static long number(JSONObject obj, String key) {
        Object raw = obj.opt(key);
        require(raw instanceof Integer || raw instanceof Long);
        long value = ((Number)raw).longValue();
        require(value >= 0);
        return value;
    }

    private static int integer(JSONObject obj, String key) {
        if (!obj.has(key)) return 0;
        long n = number(obj,key);
        require(n < Integer.MAX_VALUE);
        return (int)n;
    }

    private static byte code(JSONObject obj, String field, String[] options) {
        if (!obj.has(field)) return 0;
        Object raw = obj.opt(field);
        for (byte i=0; i<options.length; i++) if (options[i].equals(raw)) return i;
        throw new IllegalArgumentException("Invalid Heartseed choice");
    }

    private static void putRef(ByteBuffer out, JSONObject ref) {
        int count = ref == null ? 0 : integer(ref,"count");
        Object last = ref != null && ref.has("last") ? ref.opt("last") : "";
        out.putInt(count);
        if (count == 0) {
            require("".equals(last));
            return;
        }
        require(last instanceof String && ((String)last).matches("[a-fA-F0-9]{64}"));
        String hex = (String)last;
        for (int i=0; i<64; i+=2) out.put((byte)Integer.parseInt(hex.substring(i,i+2),16));
    }

    private static JSONObject getRef(ByteBuffer in) throws Exception {
        int count = in.getInt();
        require(count >= 0 && count < Integer.MAX_VALUE);
        StringBuilder hex = new StringBuilder();
        if (count > 0) for (int i=0; i<32; i++) {
            int v = in.get() & 255;
            hex.append(HEX.charAt(v >>> 4)).append(HEX.charAt(v & 15));
        }
        return new JSONObject().put("count",count).put("last",hex.toString());
    }

    private static void vote(Set<Integer> seen, int round, int id, long at, int choice) {
        require(id > 0 && id <= round && seen.add(id));
        require(at >= 0 && at <= 253402300799999L && choice > 0 && choice < CHOICES.length);
    }

    private static byte[] crypt(int mode, String pass, byte[] header, byte[] body) throws Exception {
        byte[] salt = Arrays.copyOfRange(header,HEADER,HEADER+16);
        byte[] iv = Arrays.copyOfRange(header,HEADER+16,HEADER+28);
        char[] password = pass.toCharArray();
        PBEKeySpec spec = new PBEKeySpec(password,salt,KDF_ROUNDS,256);
        Arrays.fill(password,'\0');
        byte[] key = null;
        try {
            key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(mode,new SecretKeySpec(key,"AES"),new GCMParameterSpec(128,iv));
            cipher.updateAAD(header);
            return cipher.doFinal(body);
        } finally {
            spec.clearPassword();
            if (key != null) Arrays.fill(key,(byte)0);
        }
    }

    public static byte[] pack(JSONObject state, JSONObject proof, JSONObject lens, String pass) throws Exception {
        require(state != null);
        boolean locked = encrypted(pass);
        ByteBuffer out = ByteBuffer.allocate(MAX_BYTES);
        JSONObject prefs=settings(state);
        out.put(MAGIC);
        out.put((byte)(prefs.length()==0 ? 1 : 2));
        out.put((byte)(locked ? 1 : 0));
        out.put(new byte[]{1,1,1});
        if (locked) {
            byte[] random = new byte[28];
            new SecureRandom().nextBytes(random);
            out.put(random);
        }
        int start = out.position();
        int round = integer(state,"round");
        out.putInt(round);
        out.put(code(state,"choice",CHOICES));
        out.put(code(state,"feedback",FEEDBACK));
        JSONArray rows = state.has("votes") ? state.getJSONArray("votes") : new JSONArray();
        require(rows.length() <= MAX_VOTES);
        out.put((byte)rows.length());
        Set<Integer> seen = new HashSet<>();
        for (int i=0; i<rows.length(); i++) {
            JSONObject row = rows.getJSONObject(i);
            int id = integer(row,"round");
            long at = number(row,"at");
            byte choice = code(row,"key",CHOICES);
            vote(seen,round,id,at,choice);
            out.putInt(id);
            out.putLong(at);
            out.put(choice);
        }
        putRef(out,proof);
        putRef(out,lens);
        if (prefs.length()>0)
            for (int i=0;i<FIELDS.length;i++) out.put(code(prefs,FIELDS[i],OPTIONS[i]));
        if (locked) {
            byte[] plain = Arrays.copyOfRange(out.array(),start,out.position());
            try {
                byte[] ciphertext = crypt(Cipher.ENCRYPT_MODE,pass,Arrays.copyOf(out.array(),start),plain);
                out.position(start);
                out.put(ciphertext);
                return Arrays.copyOf(out.array(),out.position());
            } finally {
                Arrays.fill(plain,(byte)0);
                Arrays.fill(out.array(),start,out.position(),(byte)0);
            }
        } else {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            digest.update(out.array(),0,out.position());
            out.put(digest.digest());
        }
        return Arrays.copyOf(out.array(),out.position());
    }

    public static boolean needsPassphrase(byte[] bytes) {
        require(bytes != null && bytes.length <= MAX_BYTES && bytes.length >= HEADER+15+32);
        require(Arrays.equals(MAGIC,Arrays.copyOf(bytes,MAGIC.length)) &&
                (bytes[5]==1 || bytes[5]==2) && (bytes[6]==0 || bytes[6]==1) &&
                bytes[7]==1 && bytes[8]==1 && bytes[9]==1);
        if(bytes[6]==1)require(bytes.length>=HEADER+28+15+16);
        return bytes[6]==1;
    }

    public static JSONObject unpack(byte[] bytes, String pass) throws Exception {
        boolean locked = encrypted(pass);
        require(needsPassphrase(bytes)==locked);
        byte[] file = bytes.clone();
        byte[] plain;
        if (locked) {
            int start = HEADER+28;
            require(file.length >= start+15+16);
            plain = crypt(Cipher.DECRYPT_MODE,pass,Arrays.copyOf(file,start),
                    Arrays.copyOfRange(file,start,file.length));
        } else {
            int end = file.length-32;
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            digest.update(file,0,end);
            require(MessageDigest.isEqual(digest.digest(),Arrays.copyOfRange(file,end,file.length)));
            plain = Arrays.copyOfRange(file,HEADER,end);
        }
        try {
            ByteBuffer in = ByteBuffer.wrap(plain);
            int round = in.getInt(), choice = in.get() & 255, feedback = in.get() & 255, count = in.get() & 255;
            require(round >= 0 && round < Integer.MAX_VALUE && choice < CHOICES.length &&
                    feedback < FEEDBACK.length && count <= MAX_VOTES && in.remaining() >= count*13+8);
            JSONArray rows = new JSONArray();
            Set<Integer> seen = new HashSet<>();
            for (int i=0; i<count; i++) {
                int id = in.getInt();
                long at = in.getLong();
                int key = in.get() & 255;
                vote(seen,round,id,at,key);
                rows.put(new JSONObject().put("round",id).put("at",at).put("key",CHOICES[key]));
            }
            JSONObject state = new JSONObject().put("round",round).put("choice",CHOICES[choice])
                    .put("feedback",FEEDBACK[feedback]).put("votes",rows);
            JSONObject proof = getRef(in), lens = getRef(in);
            JSONObject settings=new JSONObject();
            if (file[5]==2) {
                require(in.remaining()==FIELDS.length);
                for (int i=0;i<FIELDS.length;i++) {
                    int value=in.get() & 255;
                    require(value<OPTIONS[i].length);
                    if (value!=0) settings.put(FIELDS[i],OPTIONS[i][value]);
                }
                require(settings.length()>0);
            }
            require(!in.hasRemaining());
            return new JSONObject().put("version",file[5]).put("settings",settings).put("encrypted",locked).put("method","matsu-v1")
                    .put("state",state).put("proof",proof).put("lens",lens);
        } finally {
            Arrays.fill(plain,(byte)0);
        }
    }
}
