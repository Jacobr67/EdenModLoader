package edenmod.api;

import java.util.List;

/**
 * Code entry point of a mod: set "entrypoint" in mod.json to a class implementing this interface and put the
 * mod's .jar in its folder. The loader creates ONE instance (public no-argument constructor).
 *
 * Class loading: the mod's classloader has the game's classloader as parent, so game classes
 * (net.osaris.alchemist.*, com.badlogic.gdx.*) and the loader API (edenmod.api.*) can be used directly.
 * Game names are obfuscated and change between game builds: a mod that uses them should list the exact
 * build in "gameBuild" in mod.json.
 *
 * Threading: every callback runs on the game thread.
 * Errors: an exception from a callback switches off only that callback for this mod for the session (logged,
 * shown in logs/status.txt); onDescriptorsLoaded / onBuildMenu errors switch off the whole mod.
 * F8 switch: callbacks are delivered even while the mod is switched OFF in the mod menu, so it can keep placed
 * pieces looking right; check {@link ModApi#isOn(String)} before doing gameplay things.
 *
 * Hooks marked (exact build) only fire when the game build is one this loader was checked against
 * (see {@link ModApi#exactGameBuild()} / {@link ModApi#hookReady(String)}).
 *
 * Loader API 1: onDescriptorsLoaded, onBuildMenu. Loader API 2 (loader 0.7.0): onFrame ... onChatCommand.
 * Loader API 3 (loader 0.8.0): onFrameEnd, onCamera.
 * Loader API 4 (loader 0.9.0): onVehicleUpdate (and ModApi.addGameSounds).
 */
public interface EdenMod {
    /** After the game (re)loaded its item/building descriptors, and after the loader added all mods' JSON descriptors. */
    default void onDescriptorsLoaded() {}

    /** While the build menu is being built, after the loader added the mods' menu.json entries. The list holds game element objects. */
    default void onBuildMenu(List<Object> buildMenu) {}

    // ------------------------------------------------------------------ loader API 2

    /** Start of every rendered frame (exact build). Hook name "frame". Use it for per-frame logic such as
     *  moving things, player position / velocity / collision corrections (the player is net.osaris.alchemist.u.Z). */
    default void onFrame() {}

    /**
     * A placed piece whose game behaviour is hooked was used ("interact"). Hook name "pieceUse".
     * Currently hooked behaviours: {@link ModApi#BEHAVIOUR_ELEVATOR} (35, the game's Elevator behaviour; any
     * descriptor with "CustomBehaviourId": 35 uses it).
     * @param behaviourId game behaviour id (CustomBehaviourId)
     * @param behaviour   the game's behaviour object
     * @param part        the placed part (game object)
     * @param user        who used it (the local player is net.osaris.alchemist.u.Z)
     * @return true = handled by this mod: the game's own action is skipped and later mods are not asked
     */
    default boolean onPieceUse(int behaviourId, Object behaviour, Object part, Object user) { return false; }

    /** End of the hooked behaviour's update of one placed part (every game update). Hook name "pieceUpdate". */
    default void onPieceUpdate(int behaviourId, Object behaviour, Object part) {}

    /**
     * Render / collider transform of one sub-part of a placed piece with a hooked behaviour, every frame.
     * Hook name "pieceMatrix". matrix is the libGDX Matrix4 the game uses for that sub-part: change it to move,
     * rotate or hide (e.g. scale to 0) the sub-part. Called very often: keep it cheap.
     * @param part the sub-part (game AssembledPart instance); its owner piece is reachable through game fields
     */
    default void onPieceMatrix(int behaviourId, Object behaviour, Object part, Object matrix) {}

    /** End of the build-placement target computation (every frame while the player holds a piece to build,
     *  exact build). Hook name "placement". The mod may change the game's placement target (snapping). */
    default void onPlacementTarget() {}

    /** End of a game base compartment's neighbour lookup (all sides, exact build). Hook name
     *  "compartmentNeighbours". The mod may fill in stand-in neighbours so walls open / join. */
    default void onCompartmentNeighbours(Object compartment) {}

    /** Chat command typed as /cmd (without the slash). Hook name "chat". /mods, /modmenu, /edenmods belong to the loader.
     *  @return true = handled (the game ignores it, later mods are not asked) */
    default boolean onChatCommand(String cmd) { return false; }

    // ------------------------------------------------------------------ loader API 3 (loader 0.8.0)

    /**
     * End of every rendered frame, after the game has drawn the world AND its HUD, right before the frame is shown
     * (exact build). Hook name "frameEnd". Use it to draw overlays with your own libGDX SpriteBatch (set its projection
     * to the screen size; restore nothing - the game sets its own GL state every frame) or to read the finished
     * frame (screenshots, e.g. com.badlogic.gdx.utils.ScreenUtils.getFrameBufferPixmap). Keep it cheap.
     * Also called on loading screens: check that a world is running before drawing.
     */
    default void onFrameEnd() {}

    /**
     * The game has positioned its main 3D camera for this frame, right before camera.update(true) (exact build).
     * Hook name "camera". camera is the game's com.badlogic.gdx.graphics.PerspectiveCamera: change position /
     * direction / up / fieldOfView to move the view (free cameras, photo modes). Its position is in render space
     * (world position + the game's floating origin offset). The game's own logic (player, aiming) is not changed.
     */
    default void onCamera(Object camera) {}

    // ------------------------------------------------------------------ loader API 4 (loader 0.9.0)

    /**
     * End of a land vehicle's drive step, every game update of every land vehicle (driven or parked), right before
     * the vehicle moves (exact build). Hook name "vehicle". vehicle is the game's vehicle entity (rover-type classes);
     * dt is the step time in seconds. Change its velocity or tuning here (top speed, acceleration, steering, engine
     * sound bank: see the Vehicles mod source for the field names). Runs often: keep it cheap, return early for
     * vehicles that are not yours.
     */
    default void onVehicleUpdate(Object vehicle, float dt) {}

    // ------------------------------------------------------------------ loader API 5 (loader 0.9.5)

    /**
     * The game's deferred geometry pass is finished and its G-buffer framebuffer is still bound (exact build), right
     * before DeferredFrameBuffer.end() in the in-game screen. Hook name "gbufferPass". Draw your own opaque 3D meshes
     * here and they get the game's own lighting, shadows (received), fog and post effects. Write all four G-buffer
     * outputs (colour, encoded normal, attribs, depth) and test against the bound depth buffer. The game camera is
     * net.osaris.alchemist.u.u (render space: add the floating origin, see the Wildlife source). Restore every bit of
     * GL state you change (program, VAO, buffers, textures, depth / cull / blend / stencil): the game continues its
     * frame right after. Not called on loading screens or menus without a world. Runs every frame: keep it cheap.
     */
    default void onGBufferPass() {}
}
