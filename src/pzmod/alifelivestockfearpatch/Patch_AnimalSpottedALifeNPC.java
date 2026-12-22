package pzmod.alifelivestockfearpatch;

import java.lang.reflect.Field;
import me.zed_0xff.zombie_buddy.Patch;
import zombie.characters.IsoZombie;
import zombie.characters.animals.IsoAnimal;
import zombie.characters.animals.behavior.BaseAnimalBehavior;
import zombie.iso.IsoMovingObject;
import se.krka.kahlua.vm.KahluaTable;

@Patch(className = "zombie.characters.animals.behavior.BaseAnimalBehavior", methodName = "spotted")
public class Patch_AnimalSpottedALifeNPC {

    /**
     * @param self  the BaseAnimalBehavior instance (bound via @Patch.This; spotted()
     *              is an instance method, so This is valid here).
     * @param other argument 0 of spotted() -- the thing the animal just detected.
     * @return true  -> skip the original spotted() body (A-Life NPC: ignore it)
     *         false -> run the original spotted() body unchanged (everything else)
     */
    @Patch.OnEnter(skipOn = true)
    public static boolean enter(
            @Patch.This BaseAnimalBehavior self,
            @Patch.Argument(0) IsoMovingObject other) {
        try {
            // Cheap gates first: only A-Life NPCs get any further processing.
            if (!(other instanceof IsoZombie)) {
                return false;
            }
            KahluaTable md = ((IsoZombie) other).getModData();
            if (md == null || md.rawget("ProjectALifeUID") == null) {
                return false; // a real zombie (or an untagged one) -> normal fear
            }

            // Now resolve the animal from the behavior's `parent` field.
            Field pf = BaseAnimalBehavior.class.getDeclaredField("parent");
            pf.setAccessible(true);
            IsoAnimal parent = (IsoAnimal) pf.get(self);

            // Scope: domesticated / tamed / livestock only. Wild animals keep fleeing NPCs.
            if (parent == null || parent.isWild()) {
                return false;
            }

            // Treat the A-Life NPC as "nothing detected": clear any fear target and
            // skip vanilla's detection/stress/alert/flee logic for this call.
            parent.spottedChr = null;
            return true;
        } catch (Throwable t) {
            // Any surprise -> behave exactly like vanilla.
            return false;
        }
    }
}
