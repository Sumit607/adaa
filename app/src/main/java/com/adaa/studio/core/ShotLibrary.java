package com.adaa.studio.core;

import static com.adaa.studio.core.Shot.*;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** The bundled Shot Card library. Works fully offline. */
public final class ShotLibrary {

    public static final String[] SUBJECTS = {MEN, WOMEN, COUPLE, FRIENDS, GROUP};
    public static final String[] PLACES = {"beach", "cafe", "mountain", "monument", "street", "temple", "rooftop",
            "campus", "home", "garden", "wedding", "mall"};
    public static final String[] OCCASIONS = {"casual", "trip", "wedding", "festival", "birthday", "date", "college",
            "office", "graduation"};
    public static final String[] OUTFITS = {"casual", "streetwear", "formal", "dress", "saree", "kurta", "lehenga", "sherwani"};

    private static List<Shot> all;

    public static synchronized List<Shot> all() {
        if (all == null) all = Collections.unmodifiableList(build());
        return all;
    }

    public static Shot byId(String id) {
        for (Shot s : all()) if (s.id.equals(id)) return s;
        return null;
    }

    private static Shot s(List<Shot> l, String id, String subject, String title) {
        Shot s = new Shot(id, subject, title);
        l.add(s);
        return s;
    }

    private static List<Shot> build() {
        List<Shot> l = new ArrayList<>();

        // ------------------------------------------------------------------ WOMEN
        s(l, "w_beach_lookback", WOMEN, "Over-the-shoulder beach walk").at("beach").occ("trip", "casual").wear("dress", "casual")
                .light(GOLDEN).trend()
                .steps("Walk slowly away from the camera along the waterline", "Turn your shoulders about 45° back towards the lens", "Look back with a soft, closed-mouth smile")
                .angle("Low angle - phone at waist height, tilted up slightly").frame("Full body, you on the left third, horizon straight · 4:5")
                .outfitTip("Flowy dress or kurta in white, pastel or sunset colours; avoid busy prints")
                .lightTip("Golden hour, face the sun side-on so it rims your hair").grade("warm_film")
                .format("Carousel opener").reel("Slow-motion walk; turn back exactly on the beat drop")
                .fig(Pose.LOOK_BACK, .38f, .9f, false);
        s(l, "w_cafe_window", WOMEN, "Candid café window seat").at("cafe").occ("casual", "date", "birthday").wear("casual", "dress")
                .light(INDOOR).trend()
                .steps("Sit side-on to a window with your cup in both hands", "Look out of the window, not at the camera", "Photographer catches you mid-laugh or mid-sip")
                .angle("Eye level, shot from across the table").frame("Waist up, window light on your face, cup in frame · 4:5")
                .outfitTip("Knit, linen shirt or solid-colour top; neutral tones look best with café interiors")
                .lightTip("Window light only - switch off the flash, turn off warm bulbs behind you").grade("bright_airy")
                .format("Single post").reel("Pour or stir shot, then cut to you laughing")
                .fig(Pose.SIT, .5f, 1f, false);
        s(l, "w_saree_twirl", WOMEN, "Saree pallu twirl").at("temple", "garden", "wedding", "home").occ("festival", "wedding")
                .wear("saree", "lehenga").light(GOLDEN).trend()
                .steps("Hold the pallu (or dupatta) open with both arms", "Do a slow half-twirl", "Shoot in burst and pick the frame where the fabric is fully open")
                .angle("Slightly low angle, phone at chest height").frame("Full body with space around you for the fabric · 4:5")
                .outfitTip("Light silk, chiffon or organza saree that flows; bright colours pop against stone or greenery")
                .lightTip("Soft evening light; avoid harsh noon sun on the face").grade("wedding_gold")
                .format("Single post or reel").reel("Twirl in slow motion with a festive track")
                .fig(Pose.TWIRL, .5f, .95f, false);
        s(l, "w_wall_lean", WOMEN, "Colourful wall lean").at("street", "campus", "mall").occ("casual", "college").wear("casual", "streetwear", "dress")
                .light(DAY)
                .steps("Lean one shoulder on a painted or textured wall", "Cross one ankle over the other", "Look down and away, one hand in your hair or pocket")
                .angle("Eye level, phone straight - keep the wall lines vertical").frame("Full body, wall fills the frame edge to edge · 4:5")
                .outfitTip("Pick a colour that contrasts with the wall (yellow wall → blue or white outfit)")
                .lightTip("Open shade next to the wall gives even skin tone").grade("crisp_natural")
                .format("Single post").fig(Pose.LEAN_WALL, .5f, .95f, false);
        s(l, "w_hair_touch", WOMEN, "Golden-hour hair touch").at("rooftop", "beach", "mountain", "garden").occ("casual", "birthday", "trip")
                .wear("dress", "casual", "kurta").light(GOLDEN)
                .steps("Stand side-on to the sun", "Lift one hand to tuck your hair or hold it off your face", "Chin slightly down, eyes to the lens")
                .angle("Eye level, step close").frame("Head and shoulders, sun flare in a top corner · 4:5")
                .outfitTip("Off-shoulder or sleeveless tops show the warm light on skin")
                .lightTip("Shoot 20-30 minutes before sunset; let the sun sit just outside the frame").grade("honey")
                .format("Single post").reel("Close-up hair flip with sun flare").fig(Pose.HAIR_TOUCH, .5f, 1f, false);
        s(l, "w_monument_steps", WOMEN, "Heritage steps portrait").at("monument", "temple").occ("trip", "festival").wear("saree", "kurta", "dress")
                .light(DAY)
                .steps("Sit on a step two-thirds of the way up", "Spread your outfit neatly around you", "Look away to one side, hands resting on your knees")
                .angle("Low angle from the bottom of the steps").frame("Full body with the architecture above you · 4:5 or 9:16")
                .outfitTip("Solid jewel tones (emerald, maroon, mustard) stand out against stone")
                .lightTip("Morning or late afternoon - stone glows warm, crowds are smaller").grade("royal_jewel")
                .format("Single post").fig(Pose.SIT, .5f, .7f, false);
        s(l, "w_street_walk", WOMEN, "Street-style walking shot").at("street", "mall").occ("casual", "college").wear("streetwear", "casual")
                .light(DAY).trend()
                .steps("Walk towards the camera at a normal pace", "Look slightly off-camera, not into the lens", "Photographer shoots burst as your front foot lands")
                .angle("Low angle - phone at knee height").frame("Full body, street lines leading to you · 4:5")
                .outfitTip("Oversized jacket, sneakers, a bag on one shoulder for movement")
                .lightTip("Bright overcast day gives clean, even light").grade("teal_orange")
                .format("Carousel").reel("Walk to camera, jump-cut through three outfits")
                .fig(Pose.WALK, .5f, .95f, false);
        s(l, "w_lehenga_profile", WOMEN, "Lehenga side profile").at("wedding", "garden", "monument").occ("wedding", "festival").wear("lehenga", "saree")
                .light(GOLDEN)
                .steps("Turn fully side-on to the camera", "Hold your dupatta with both hands at waist height", "Look down at your hands, then slowly up to the horizon")
                .angle("Eye level from a few steps back").frame("Full body, lots of background blur · 4:5")
                .outfitTip("Show the jewellery: earrings on the camera side, hair tucked behind that ear")
                .lightTip("Backlight from the sunset or fairy lights behind you").grade("wedding_gold")
                .format("Single post").fig(Pose.PROFILE, .5f, .95f, false);
        s(l, "w_mountain_arms", WOMEN, "Arms-open mountain view").at("mountain").occ("trip").wear("casual", "dress")
                .light(DAY).trend()
                .steps("Stand on a safe edge with the valley behind you", "Face away from the camera and open your arms wide", "Tilt your head slightly up")
                .angle("Low angle, from a few metres behind").frame("You small in the frame, landscape is the hero · 4:5 or 9:16")
                .outfitTip("Red, yellow or orange jacket stands out against green and blue")
                .lightTip("Morning light, before the haze builds up").grade("crisp_natural")
                .format("Single post").reel("Drone-style walk-up shot ending in the arms-open pose")
                .fig(Pose.TWIRL, .5f, .45f, false);
        s(l, "w_home_mirror", WOMEN, "Mirror outfit check").at("home", "mall").occ("casual", "office", "college").wear("casual", "formal", "streetwear", "dress")
                .light(INDOOR)
                .steps("Stand at an angle to a full-length mirror", "Hold the phone at chest height, covering part of your face", "Pop one hip and put weight on the back leg")
                .angle("Chest height, phone straight up and down").frame("Full body in the mirror, tidy background · 9:16 for stories, 4:5 for posts")
                .outfitTip("Outfit-of-the-day pieces: layer a jacket, add one accessory")
                .lightTip("Face a window; clean the mirror first").grade("soft_pastel")
                .format("Story or carousel").reel("Outfit transition: snap or spin between looks")
                .fig(Pose.STAND_HIP, .5f, .95f, false);
        s(l, "w_diwali_diya", WOMEN, "Diya glow close-up").at("home", "temple").occ("festival").wear("saree", "kurta", "lehenga")
                .light(NIGHT).trend()
                .steps("Sit with a lit diya cupped in both hands at chin height", "Look down at the flame", "Then look up to the lens with a small smile")
                .angle("Eye level, close").frame("Head and hands, background lights blurred · 4:5")
                .outfitTip("Gold jewellery and a bindi catch the flame light")
                .lightTip("Turn off room lights; let the diyas and fairy lights do the work").grade("festive_red")
                .format("Single post").reel("Light the diya in close-up, pull back to your face")
                .fig(Pose.SIT, .5f, 1f, false);
        s(l, "w_grad_jump", WOMEN, "Graduation cap toss").at("campus").occ("graduation", "college").wear("formal", "dress", "saree")
                .light(DAY)
                .steps("Hold your cap or file in one hand", "Jump and throw it up on the count of three", "Shoot burst - pick the frame at the top of the jump")
                .angle("Very low angle, phone near the ground pointing up").frame("Full body with sky behind · 4:5")
                .outfitTip("Gown or formal wear; keep shoes visible")
                .lightTip("Midday is fine here - the sky gives a clean background").grade("bright_airy")
                .format("Carousel").fig(Pose.JUMP, .5f, .85f, false);

        // ------------------------------------------------------------------ MEN
        s(l, "m_pockets_street", MEN, "Hands-in-pockets street portrait").at("street", "campus", "mall").occ("casual", "college", "office")
                .wear("casual", "streetwear", "formal").light(DAY).trend()
                .steps("Stand with weight on your back leg", "Hands loosely in pockets, thumbs out", "Look just past the camera, relaxed jaw")
                .angle("Slightly low angle, phone at chest height").frame("Knees up, street blurred behind · 4:5")
                .outfitTip("Plain tee or shirt with an overshirt or jacket; one watch, nothing else")
                .lightTip("Stand in open shade; avoid sun overhead which creates eye shadows").grade("teal_orange")
                .format("Single post").fig(Pose.POCKETS, .5f, 1f, false);
        s(l, "m_cuff_formal", MEN, "Adjusting the cuff").at("wedding", "rooftop", "home").occ("wedding", "office", "date")
                .wear("formal", "sherwani", "kurta").light(ANY)
                .steps("Stand at 45° to the camera", "Bring both hands together at chest height and adjust a cuff or watch", "Look down at your hands")
                .angle("Eye level").frame("Waist up, hands in focus · 4:5")
                .outfitTip("Blazer, bandhgala or sherwani; cufflinks or a watch give you something to adjust")
                .lightTip("Side light from a window or warm lamp").grade("cinematic_fade")
                .format("Single post").reel("Close-up cuff → button → look up, three quick cuts")
                .fig(Pose.CUFF, .5f, 1f, false);
        s(l, "m_wall_lean", MEN, "Casual wall lean").at("street", "campus", "cafe").occ("casual", "college").wear("casual", "streetwear")
                .light(DAY)
                .steps("Lean your back against a wall", "Cross one foot over the other", "One hand in a pocket, look away from the camera")
                .angle("Eye level, a few steps away").frame("Full body · 4:5")
                .outfitTip("Denim jacket or overshirt; sneakers or boots")
                .lightTip("Shade beside a bright wall bounces nice light on your face").grade("faded_90s")
                .format("Single post").fig(Pose.LEAN_WALL, .5f, .95f, true);
        s(l, "m_steps_sit", MEN, "Sitting on steps, elbows on knees").at("monument", "campus", "street").occ("casual", "trip", "college")
                .wear("casual", "kurta", "streetwear").light(GOLDEN)
                .steps("Sit on a step with knees apart", "Rest your forearms on your knees, hands loosely together", "Look off to the side, then straight into the lens")
                .angle("Eye level to the seated you - photographer crouches").frame("Full body, leading lines of the steps · 4:5")
                .outfitTip("Kurta with rolled sleeves or a plain tee; avoid logos")
                .lightTip("Late afternoon side light").grade("kodak_warm")
                .format("Single post").fig(Pose.SIT, .5f, .95f, false);
        s(l, "m_mountain_back", MEN, "Back to camera, facing the view").at("mountain", "beach").occ("trip").wear("casual")
                .light(DAY).trend()
                .steps("Walk to the edge of the view", "Stand with your back to the camera, hands in jacket pockets", "Turn your head slightly to one side so your profile shows")
                .angle("Low angle from behind").frame("You small on the bottom third, landscape fills the rest · 4:5")
                .outfitTip("Solid jacket in a warm colour; a cap or beanie adds character")
                .lightTip("Morning or after rain for clear air").grade("crisp_natural")
                .format("Single post").fig(Pose.POCKETS, .5f, .45f, true);
        s(l, "m_crouch_street", MEN, "Street crouch").at("street", "rooftop").occ("casual").wear("streetwear")
                .light(NIGHT).trend()
                .steps("Crouch low with elbows on your knees", "Hands clasped in front", "Look straight into the lens, no smile")
                .angle("Slightly high angle, photographer standing").frame("Full body, neon or street lights behind · 4:5")
                .outfitTip("Hoodie, cargos, chunky sneakers")
                .lightTip("Stand under a street lamp or shop sign; keep phone night mode on").grade("teal_orange")
                .format("Single post").reel("Beat-synced cuts of three street poses").fig(Pose.CROUCH, .5f, .95f, false);
        s(l, "m_kurta_festive", MEN, "Festive kurta portrait").at("home", "temple", "wedding").occ("festival", "wedding")
                .wear("kurta", "sherwani").light(NIGHT)
                .steps("Stand near fairy lights or a decorated doorway", "One hand in a kurta pocket or holding a diya", "Slight smile, chin down a touch")
                .angle("Eye level").frame("Waist up, lights blurred behind · 4:5")
                .outfitTip("Kurta with a Nehru jacket; one bold colour plus neutrals")
                .lightTip("Keep two metres between you and the lights for big bokeh balls").grade("wedding_gold")
                .format("Single post").fig(Pose.POCKETS, .5f, 1f, false);
        s(l, "m_walk_office", MEN, "Mid-stride walk").at("street", "campus", "mall").occ("office", "casual").wear("formal", "casual")
                .light(DAY)
                .steps("Walk towards the camera", "Look to the side as if spotting a friend", "Burst shoot; pick the frame where one foot is lifted")
                .angle("Low angle, phone at knee height").frame("Full body · 4:5")
                .outfitTip("Chinos, shirt and loafers or a smart jacket")
                .lightTip("Shoot with the sun behind the photographer").grade("crisp_natural")
                .format("Single post").fig(Pose.WALK, .5f, .95f, true);
        s(l, "m_cafe_profile", MEN, "Café side profile").at("cafe").occ("casual", "date").wear("casual", "formal")
                .light(INDOOR)
                .steps("Sit side-on at a window table", "Hold your coffee near your chin", "Look out of the window - full profile")
                .angle("Eye level from across the room").frame("Waist up, café details in the foreground · 4:5")
                .outfitTip("Earth tones - olive, beige, brown")
                .lightTip("Window light on the far side of your face").grade("cinematic_fade")
                .format("Single post").fig(Pose.PROFILE, .5f, 1f, false);

        // ------------------------------------------------------------------ COUPLE
        s(l, "c_beach_walk", COUPLE, "Holding hands on the shore").at("beach").occ("date", "trip").wear("casual", "dress")
                .light(GOLDEN).trend()
                .steps("Walk away from the camera holding hands", "One of you looks back over the shoulder", "The other keeps walking, looking at the sea")
                .angle("Low angle from behind").frame("Full body, waves in the foreground · 4:5")
                .outfitTip("Matching colour family - whites and beiges, or both in pastels")
                .lightTip("Sunset behind you for silhouettes, or side-on for faces").grade("sunset_glow")
                .format("Carousel opener").reel("Walk away, then run back into the frame laughing")
                .fig(Pose.WALK, .38f, .85f, false).fig(Pose.LOOK_BACK, .6f, .88f, true);
        s(l, "c_forehead", COUPLE, "Forehead touch").at("garden", "rooftop", "wedding", "home").occ("date", "wedding")
                .wear("lehenga", "sherwani", "dress", "formal", "saree").light(GOLDEN).trend()
                .steps("Stand close, facing each other", "Touch foreheads and close your eyes", "One partner's hand on the other's cheek or waist")
                .angle("Eye level, side-on").frame("Waist up, both profiles · 4:5")
                .outfitTip("Coordinated colours, not identical")
                .lightTip("Backlight between your faces - sun or fairy lights").grade("honey")
                .format("Single post").fig(Pose.PROFILE, .42f, 1f, false).fig(Pose.PROFILE, .58f, .96f, true);
        s(l, "c_pre_wedding_twirl", COUPLE, "Twirl under the arm").at("garden", "monument", "beach", "wedding").occ("wedding", "date")
                .wear("lehenga", "dress", "saree").light(GOLDEN)
                .steps("One partner holds the other's hand up high", "The other spins under the arm", "Burst shoot and pick the frame mid-spin, both smiling")
                .angle("Slightly low angle").frame("Full body, room for the outfit to flare · 4:5")
                .outfitTip("Flared lehenga or dress shows the spin")
                .lightTip("Golden hour; avoid deep shadows on faces").grade("wedding_gold")
                .format("Reel or post").reel("Slow-motion spin in 120 fps")
                .fig(Pose.TWIRL, .4f, .9f, false).fig(Pose.WAVE, .62f, .95f, true);
        s(l, "c_cafe_table", COUPLE, "Across the café table").at("cafe").occ("date", "birthday").wear("casual", "dress")
                .light(INDOOR)
                .steps("Sit across the table from each other", "Both hold your cups, lean in slightly", "Laugh at something real - photographer tells a joke")
                .angle("Eye level from the side of the table").frame("Both profiles, table in frame · 4:5")
                .outfitTip("Neutral tones that match the café")
                .lightTip("Sit beside a window").grade("faded_90s")
                .format("Single post").fig(Pose.SIT, .32f, 1f, false).fig(Pose.SIT, .68f, 1f, true);
        s(l, "c_back_to_back", COUPLE, "Back to back").at("street", "campus", "mountain").occ("casual", "college", "date").wear("casual", "streetwear")
                .light(DAY)
                .steps("Stand back to back", "Both cross your arms", "Turn your heads towards the camera with a smirk")
                .angle("Eye level").frame("Knees up · 4:5")
                .outfitTip("Matching denim or matching colours")
                .lightTip("Even shade so neither face is in shadow").grade("crisp_natural")
                .format("Single post").fig(Pose.POCKETS, .42f, 1f, false).fig(Pose.POCKETS, .58f, .96f, true);
        s(l, "c_monument_frame", COUPLE, "Framed in an archway").at("monument", "temple").occ("trip", "wedding")
                .wear("saree", "kurta", "lehenga", "sherwani").light(DAY)
                .steps("Stand in the centre of an arch or doorway", "Face each other, holding both hands", "Look at each other, not the camera")
                .angle("From far back, eye level, arch symmetrical").frame("Small in frame, architecture around you · 4:5")
                .outfitTip("Bright colours stand out against stone")
                .lightTip("Shade inside the arch, bright background").grade("royal_jewel")
                .format("Single post").fig(Pose.PROFILE, .45f, .55f, false).fig(Pose.PROFILE, .55f, .53f, true);
        s(l, "c_piggyback", COUPLE, "Piggyback laugh").at("beach", "campus", "garden").occ("casual", "date", "trip").wear("casual")
                .light(DAY)
                .steps("One partner climbs on the other's back", "Both look at the camera and laugh", "Burst shoot while walking forward")
                .angle("Slightly low").frame("Full body · 4:5")
                .outfitTip("Comfortable casual wear and sneakers")
                .lightTip("Sun behind the photographer").grade("bright_airy")
                .format("Single post").fig(Pose.WALK, .5f, .95f, false).fig(Pose.WAVE, .5f, .7f, true);
        s(l, "c_rooftop_city", COUPLE, "City lights silhouette").at("rooftop").occ("date", "birthday").wear("formal", "dress", "casual")
                .light(NIGHT).trend()
                .steps("Stand at the railing facing each other", "Hold hands between you", "Lean in close - noses almost touching")
                .angle("Eye level, side-on").frame("Waist up, city skyline behind · 4:5")
                .outfitTip("Dark outfits make cleaner silhouettes")
                .lightTip("Blue hour, 15-25 minutes after sunset").grade("teal_orange")
                .format("Single post").fig(Pose.PROFILE, .42f, .95f, false).fig(Pose.PROFILE, .58f, .92f, true);
        s(l, "c_haldi", COUPLE, "Haldi laugh").at("home", "wedding").occ("wedding", "festival").wear("kurta", "saree", "lehenga")
                .light(DAY)
                .steps("Sit side by side on the low stool", "One applies haldi on the other's cheek", "Both laugh - shoot burst")
                .angle("Eye level, close").frame("Waist up, marigolds in the foreground · 4:5")
                .outfitTip("Yellow, white or pastel outfits")
                .lightTip("Open daylight; avoid yellow bulbs that turn everything orange").grade("festive_red")
                .format("Carousel").fig(Pose.SIT, .4f, 1f, false).fig(Pose.SIT, .6f, 1f, true);
        s(l, "c_mountain_hug", COUPLE, "Hug with a view").at("mountain").occ("trip", "date").wear("casual")
                .light(DAY)
                .steps("Hug from behind - one partner wraps arms around the other", "Both face the view", "Look at each other and smile")
                .angle("Low angle from the side").frame("Couple on one third, valley on the rest · 4:5")
                .outfitTip("Contrasting jackets in warm colours")
                .lightTip("Morning clear sky").grade("kodak_warm")
                .format("Single post").fig(Pose.STAND_HIP, .46f, .6f, false).fig(Pose.PROFILE, .54f, .62f, true);

        // ------------------------------------------------------------------ 2 FRIENDS
        s(l, "f_walk_talk", FRIENDS, "Walk and talk").at("street", "campus", "mall").occ("casual", "college").wear("casual", "streetwear")
                .light(DAY).trend()
                .steps("Walk side by side towards the camera", "Talk to each other naturally, one laughs", "Photographer walks backwards and shoots burst")
                .angle("Low angle, knee height").frame("Full body, both centred · 4:5")
                .outfitTip("Coordinate colours - one light, one dark")
                .lightTip("Bright overcast day").grade("crisp_natural")
                .format("Single post").reel("Walk-and-talk with captions of your inside joke")
                .fig(Pose.WALK, .4f, .95f, false).fig(Pose.WALK, .6f, .95f, true);
        s(l, "f_steps_sit", FRIENDS, "Steps hangout").at("campus", "monument", "street").occ("college", "casual").wear("casual", "kurta")
                .light(GOLDEN)
                .steps("Sit one step apart", "The higher friend leans an arm on the other's shoulder", "Both look at the camera; then shoot a candid laughing frame")
                .angle("Eye level").frame("Full body · 4:5")
                .outfitTip("Same colour family, different shades")
                .lightTip("Late afternoon side light").grade("kodak_warm")
                .format("Carousel").fig(Pose.SIT, .4f, .85f, false).fig(Pose.SIT, .6f, .95f, true);
        s(l, "f_beach_jump", FRIENDS, "Jump together").at("beach", "mountain", "campus").occ("trip", "college", "graduation").wear("casual")
                .light(DAY).trend()
                .steps("Stand side by side", "Count to three and jump together, arms up", "Photographer shoots burst from very low")
                .angle("Lowest possible angle, phone on the ground").frame("Full body with lots of sky · 4:5")
                .outfitTip("Bright colours against blue sky")
                .lightTip("Sun behind the photographer").grade("bright_airy")
                .format("Single post").fig(Pose.JUMP, .38f, .8f, false).fig(Pose.JUMP, .62f, .8f, true);
        s(l, "f_mirror_selfie", FRIENDS, "Matching mirror selfie").at("home", "mall").occ("casual", "birthday").wear("casual", "dress", "streetwear")
                .light(INDOOR)
                .steps("Stand side by side at a large mirror", "Both strike the same pose", "One holds the phone at chest height")
                .angle("Chest height").frame("Full body · 9:16 story or 4:5 post")
                .outfitTip("Twin outfits or the same outfit in two colours")
                .lightTip("Face a window or a ring light").grade("soft_pastel")
                .format("Story").fig(Pose.STAND_HIP, .4f, .95f, false).fig(Pose.STAND_HIP, .6f, .95f, true);
        s(l, "f_festival_colors", FRIENDS, "Holi colour throw").at("street", "home", "garden").occ("festival").wear("kurta", "casual")
                .light(DAY).trend()
                .steps("Stand facing each other", "Throw gulal at each other at the same moment", "Burst shoot - the colour cloud is the hero")
                .angle("Eye level, side-on").frame("Waist up · 4:5")
                .outfitTip("White kurtas so the colours show; cover your phone with a zip bag")
                .lightTip("Bright sun behind you lights up the powder").grade("festive_red")
                .format("Reel or carousel").reel("120 fps slow motion of the throw")
                .fig(Pose.WAVE, .4f, 1f, false).fig(Pose.WAVE, .6f, 1f, true);
        s(l, "f_cafe_cheers", FRIENDS, "Café cheers").at("cafe").occ("birthday", "casual").wear("casual")
                .light(INDOOR)
                .steps("Sit side by side", "Clink your cups or glasses in the middle", "Look at each other and laugh")
                .angle("Slightly high angle across the table").frame("Waist up, drinks in focus · 4:5")
                .outfitTip("Contrasting solid colours")
                .lightTip("Window seat").grade("faded_90s")
                .format("Single post").fig(Pose.SIT, .38f, 1f, false).fig(Pose.SIT, .62f, 1f, true);
        s(l, "f_grad", FRIENDS, "Graduation hug").at("campus").occ("graduation").wear("formal", "saree", "kurta")
                .light(DAY)
                .steps("Side hug, outer arms holding your degrees", "Both look at the camera and smile", "Then one candid frame looking at each other")
                .angle("Eye level").frame("Waist up, campus building behind · 4:5")
                .outfitTip("Formal or ethnic in complementary colours")
                .lightTip("Shade under a tree for even faces").grade("crisp_natural")
                .format("Carousel").fig(Pose.STAND_HIP, .42f, 1f, false).fig(Pose.STAND_HIP, .58f, 1f, true);

        // ------------------------------------------------------------------ GROUP
        s(l, "g_v_formation", GROUP, "V formation").at("street", "campus", "rooftop").occ("college", "office", "casual").wear("casual", "streetwear", "formal")
                .light(DAY).trend()
                .steps("Tallest or birthday person stands in front at the centre", "Others step back diagonally on both sides in a V", "Everyone crosses arms or puts hands in pockets")
                .angle("Low angle, phone at waist height").frame("Full body, everyone's feet visible · 4:5")
                .outfitTip("Pick a colour theme (all black, all denim, all white)")
                .lightTip("Even shade so no one squints").grade("teal_orange")
                .format("Single post").reel("Walk into the V one by one on the beat")
                .fig(Pose.POCKETS, .5f, .95f, false).fig(Pose.POCKETS, .33f, .85f, false).fig(Pose.POCKETS, .67f, .85f, true)
                .fig(Pose.POCKETS, .17f, .75f, false).fig(Pose.POCKETS, .83f, .75f, true);
        s(l, "g_jump", GROUP, "Group jump").at("beach", "mountain", "campus").occ("trip", "graduation", "college").wear("casual")
                .light(DAY).trend()
                .steps("Line up side by side with a little space between you", "Count to three and jump with arms up", "Burst shoot and pick the frame where everyone is in the air")
                .angle("Lowest angle, phone on the ground").frame("Full body, lots of sky · 4:5 or 16:9 carousel")
                .outfitTip("Bright colours; everyone in a different one")
                .lightTip("Sun behind the photographer").grade("bright_airy")
                .format("Single post").fig(Pose.JUMP, .2f, .7f, false).fig(Pose.JUMP, .4f, .72f, true)
                .fig(Pose.JUMP, .6f, .72f, false).fig(Pose.JUMP, .8f, .7f, true);
        s(l, "g_steps_tiers", GROUP, "Stairs in tiers").at("campus", "monument", "street").occ("college", "office", "graduation").wear("casual", "formal", "kurta")
                .light(ANY)
                .steps("Spread across three steps: back row standing, middle sitting, front crouching", "Leave a face-sized gap between heads", "Everyone leans slightly towards the centre")
                .angle("Eye level with the middle row").frame("Everyone fully visible, no cut-off feet · 4:5")
                .outfitTip("Coordinated colours; tall people at the back edges")
                .lightTip("Shade or overcast so nobody is half in sun").grade("crisp_natural")
                .format("Single post").fig(Pose.STAND_HIP, .3f, .6f, false).fig(Pose.STAND_HIP, .7f, .6f, true)
                .fig(Pose.SIT, .4f, .75f, false).fig(Pose.SIT, .6f, .75f, true).fig(Pose.CROUCH, .5f, .85f, false);
        s(l, "g_walk_line", GROUP, "Squad walk").at("street", "mall", "campus").occ("casual", "college", "birthday").wear("streetwear", "casual")
                .light(DAY).trend()
                .steps("Walk towards the camera in a straight line, shoulder to shoulder", "Everyone looks somewhere different", "Photographer backs away and shoots burst")
                .angle("Low angle, knee height").frame("Full body, street vanishing behind · 4:5")
                .outfitTip("Matching theme (all black, or one colour each)")
                .lightTip("Overcast or shade").grade("cinematic_fade")
                .format("Reel").reel("Slow-motion squad walk with a trending audio")
                .fig(Pose.WALK, .2f, .85f, false).fig(Pose.WALK, .4f, .87f, true).fig(Pose.WALK, .6f, .87f, false).fig(Pose.WALK, .8f, .85f, true);
        s(l, "g_birthday_cake", GROUP, "Birthday cake moment").at("home", "cafe").occ("birthday").wear("casual", "dress")
                .light(INDOOR)
                .steps("Birthday person sits at the centre with the cake", "Friends lean in from behind and the sides", "Shoot while the candles are lit, then the blow")
                .angle("Slightly high angle, above the cake").frame("Waist up, cake in the foreground · 4:5")
                .outfitTip("Birthday person in a bold colour, others neutral")
                .lightTip("Turn on one soft lamp; candles add the glow").grade("honey")
                .format("Carousel").fig(Pose.SIT, .5f, 1f, false).fig(Pose.WAVE, .25f, .85f, false).fig(Pose.STAND_HIP, .75f, .85f, true);
        s(l, "g_wedding_squad", GROUP, "Bride or groom squad").at("wedding", "garden").occ("wedding").wear("lehenga", "sherwani", "saree", "kurta")
                .light(GOLDEN).trend()
                .steps("Bride or groom at the centre", "Squad on both sides, angled 45° inward", "Everyone looks at the centre person for one shot, then at the camera")
                .angle("Eye level, from far enough to get full outfits").frame("Full body · 4:5")
                .outfitTip("Squad in one colour, centre person in a contrasting one")
                .lightTip("Golden hour or warm fairy-light backdrop").grade("wedding_gold")
                .format("Carousel").reel("Squad entry walk in slow motion")
                .fig(Pose.STAND_HIP, .5f, .95f, false).fig(Pose.PROFILE, .3f, .9f, false).fig(Pose.PROFILE, .7f, .9f, true)
                .fig(Pose.PROFILE, .12f, .85f, false).fig(Pose.PROFILE, .88f, .85f, true);
        s(l, "g_circle_down", GROUP, "Looking down circle").at("garden", "campus", "beach").occ("college", "trip", "birthday").wear("casual")
                .light(DAY)
                .steps("Lie on the grass or sand in a circle, heads together at the centre", "Everyone looks straight up", "Photographer stands over you and shoots straight down")
                .angle("Directly overhead (top-down)").frame("All faces in the centre · 1:1")
                .outfitTip("Different bright colours look like petals")
                .lightTip("Shade to avoid squinting").grade("crisp_natural")
                .format("Single post").fig(Pose.SIT, .3f, .7f, false).fig(Pose.SIT, .5f, .7f, false).fig(Pose.SIT, .7f, .7f, true);
        s(l, "g_office_team", GROUP, "Team photo with attitude").at("campus", "home", "rooftop", "mall").occ("office").wear("formal", "casual")
                .light(ANY)
                .steps("Stand in a staggered line, shoulders angled to the centre", "Arms crossed or hands in pockets", "Count down and shoot one serious, one laughing")
                .angle("Eye level, slightly low").frame("Knees up, everyone sharp · 4:5")
                .outfitTip("Smart casual; avoid bright logos")
                .lightTip("Window light or open shade").grade("crisp_natural")
                .format("Single post").fig(Pose.POCKETS, .2f, .88f, false).fig(Pose.POCKETS, .4f, .92f, false)
                .fig(Pose.POCKETS, .6f, .92f, true).fig(Pose.POCKETS, .8f, .88f, true);
        s(l, "g_garba", GROUP, "Garba circle").at("home", "street", "wedding").occ("festival").wear("lehenga", "kurta")
                .light(NIGHT).trend()
                .steps("Form a circle holding dandiyas up", "Everyone mid-step in the same direction", "Shoot burst; pick the frame with the best swirl of outfits")
                .angle("Slightly high angle").frame("Full circle in frame · 4:5")
                .outfitTip("Chaniya choli and kediyu in bright mirror-work")
                .lightTip("Night mode on; stay close to the stage lights").grade("festive_red")
                .format("Reel").reel("Spin the camera with the circle for a dizzy transition")
                .fig(Pose.TWIRL, .25f, .8f, false).fig(Pose.WAVE, .5f, .85f, false).fig(Pose.TWIRL, .75f, .8f, true);

        return l;
    }
}
