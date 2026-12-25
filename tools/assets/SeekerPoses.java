import com.paintedprophunt.seeker.client.HandView;
import com.paintedprophunt.seeker.client.Stance;
import org.joml.Matrix4f;

/** Prints solved poses for seeker_poses.py: name shot equip prone carry tuck yaw pitch limb stride, one per line on stdin. */
public final class SeekerPoses {
    public static void main(String[] a) {
        var in = new java.util.Scanner(System.in);
        while (in.hasNextLine()) {
            String[] f = in.nextLine().trim().split(" +");
            if (f.length < 10) continue;
            Stance s = new Stance(); Stance.In i = s.in;
            float[] n = new float[9]; for (int k = 0; k < 9; k++) n[k] = Float.parseFloat(f[k + 1]);
            i.shot = n[0]; i.equip = n[1]; i.prone = n[2]; i.carry = n[3]; i.tuck = n[4]; i.yaw = (float) Math.toRadians(n[5]); i.pitch = (float) Math.toRadians(n[6]); i.limb = n[7]; i.stride = n[8]; i.age = 20;
            s.solve(); HandView h = new HandView(); h.solve(i);
            StringBuilder o = new StringBuilder("{\"name\":\"" + f[0] + "\",\"shot\":" + i.shot + ",\"root\":[" + s.rootBack + "," + s.rootUp + "," + s.rootTip + "," + s.rootSway + "],\"miss\":[" + s.rightMiss + "," + s.leftMiss + "]");
            joint(o, "head", s.head); joint(o, "body", s.body); joint(o, "right", s.right); joint(o, "left", s.left); joint(o, "rightLeg", s.rightLeg); joint(o, "leftLeg", s.leftLeg);
            matrix(o, "rifle", s.rifle); matrix(o, "fp", h.rifle);
            o.append(",\"hands\":[").append(v(h.right)).append(',').append(v(h.rightArm)).append(',').append(v(h.left)).append(',').append(v(h.leftArm)).append("]}");
            System.out.println(o);
        }
    }
    static String v(org.joml.Vector3f v) { return "[" + v.x + "," + v.y + "," + v.z + "]"; }
    static void joint(StringBuilder o, String n, Stance.Joint j) { o.append(",\"" + n + "\":[" + j.x + "," + j.y + "," + j.z + "," + j.rx + "," + j.ry + "," + j.rz + "]"); }
    static void matrix(StringBuilder o, String n, Matrix4f m) { float[] f = new float[16]; m.get(f); o.append(",\"" + n + "\":" + java.util.Arrays.toString(f)); }
}
