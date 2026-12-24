package com.eastcompany.eastsub.eastMain.scale

import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.World
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Player
import java.lang.reflect.Array as ReflectArray
import java.lang.reflect.Field
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Method
import java.util.logging.Level
import java.util.logging.Logger

object WorldGuardScaleGuard {

    private const val FLAG_NAME = "mob-scale"
    private const val FLAG_CONFLICT_EXCEPTION =
        "com.sk89q.worldguard.protection.flags.registry.FlagConflictException"

    @Volatile
    private var mobScaleFlag: Any? = null

    @Volatile
    private var handles: ReflectionHandles? = null

    @Volatile
    private var warnedFailure: Boolean = false

    internal class ReflectionHandles(
        val stateFlagClass: Class<*>,
        val emptyStateFlags: Any,
        val wgGetInstance: Method,
        val getPlatform: Method,
        val getGlobalStateManager: Method,
        val getWorldConfig: Method,
        val useRegions: Field,
        val getSessionManager: Method,
        val hasBypass: Method,
        val getRegionContainer: Method,
        val createQuery: Method,
        val getApplicableRegions: Method,
        val queryState: Method,
        val testBuild: Method,
        val wgPluginInst: Method,
        val wrapPlayer: Method,
        val adaptWorld: Method,
        val adaptLocation: Method
    )

    fun registerFlag(logger: Logger) {
        val wgPlugin = try {
            Bukkit.getPluginManager().getPlugin("WorldGuard")
        } catch (_: Throwable) {
            null
        }
        val classLoader = wgPlugin?.javaClass?.classLoader ?: WorldGuardScaleGuard::class.java.classLoader
        try {
            val wgClass = Class.forName("com.sk89q.worldguard.WorldGuard", false, classLoader)
            val wg = wgClass.getMethod("getInstance").invoke(null) ?: return
            val registry = wgClass.getMethod("getFlagRegistry").invoke(wg) ?: return
            registerFlag(registry, classLoader, logger)
        } catch (_: ClassNotFoundException) {
            return
        } catch (_: NoClassDefFoundError) {
            return
        } catch (e: Throwable) {
            logger.log(Level.WARNING, "[EastMain] WorldGuard フラグ '$FLAG_NAME' の登録に失敗しました。", e)
        }
    }

    internal fun registerFlag(registry: Any, classLoader: ClassLoader, logger: Logger) {
        val registryClass = Class.forName(
            "com.sk89q.worldguard.protection.flags.registry.FlagRegistry", false, classLoader
        )
        val flagClass = Class.forName("com.sk89q.worldguard.protection.flags.Flag", false, classLoader)
        val stateFlagClass = Class.forName("com.sk89q.worldguard.protection.flags.StateFlag", false, classLoader)
        val getMethod = registryClass.getMethod("get", String::class.java)
        val existing = getMethod.invoke(registry, FLAG_NAME)
        if (existing != null) {
            if (stateFlagClass.isInstance(existing)) {
                mobScaleFlag = existing
                logger.info("[EastMain] 既存の WorldGuard フラグ '$FLAG_NAME' を再利用します。")
            } else {
                mobScaleFlag = null
                logger.warning("[EastMain] WorldGuard フラグ '$FLAG_NAME' が互換性のない型で登録済みのためスキップします。")
            }
            return
        }
        val created = stateFlagClass
            .getConstructor(String::class.java, Boolean::class.javaPrimitiveType)
            .newInstance(FLAG_NAME, false)
        val registerMethod = registryClass.getMethod("register", flagClass)
        try {
            registerMethod.invoke(registry, created)
            mobScaleFlag = created
            logger.info("[EastMain] WorldGuard フラグ '$FLAG_NAME' を登録しました。")
        } catch (e: InvocationTargetException) {
            val cause = e.cause
            if (cause != null && cause.javaClass.name == FLAG_CONFLICT_EXCEPTION) {
                val afterConflict = getMethod.invoke(registry, FLAG_NAME)
                if (afterConflict != null && stateFlagClass.isInstance(afterConflict)) {
                    mobScaleFlag = afterConflict
                    logger.info("[EastMain] 競合後の WorldGuard フラグ '$FLAG_NAME' を再利用します。")
                } else {
                    mobScaleFlag = null
                    logger.warning("[EastMain] WorldGuard フラグ '$FLAG_NAME' の競合により登録をスキップしました。")
                }
            } else if (cause is IllegalStateException) {
                mobScaleFlag = null
                logger.warning("[EastMain] WorldGuard フラグ '$FLAG_NAME' の登録にはサーバー再起動が必要です。")
            } else {
                throw e
            }
        }
    }

    fun canScaleMob(player: Player, targetMob: LivingEntity): Boolean {
        val wgPlugin = try {
            val pm = Bukkit.getPluginManager()
            if (!pm.isPluginEnabled("WorldGuard")) return true
            pm.getPlugin("WorldGuard") ?: return true
        } catch (_: Throwable) {
            return true
        }
        return try {
            val h = getOrLoadHandles(wgPlugin.javaClass.classLoader)
            val wg = h.wgGetInstance.invoke(null) ?: return true
            val platform = h.getPlatform.invoke(wg) ?: return true
            val weWorld = h.adaptWorld.invoke(null, targetMob.world) ?: return true
            val cfgManager = h.getGlobalStateManager.invoke(platform) ?: return true
            val worldConfig = h.getWorldConfig.invoke(cfgManager, weWorld) ?: return true
            if (!h.useRegions.getBoolean(worldConfig)) return true

            val wgPluginInst = h.wgPluginInst.invoke(null) ?: return true
            val localPlayer = h.wrapPlayer.invoke(wgPluginInst, player) ?: return true
            val sessionManager = h.getSessionManager.invoke(platform) ?: return true
            if (h.hasBypass.invoke(sessionManager, localPlayer, weWorld) == true) return true

            val container = h.getRegionContainer.invoke(platform) ?: return true
            val query = h.createQuery.invoke(container) ?: return true
            val weLoc = h.adaptLocation.invoke(null, targetMob.location) ?: return true
            val currentFlag = mobScaleFlag
            if (currentFlag != null && h.stateFlagClass.isInstance(currentFlag)) {
                val regions = h.getApplicableRegions.invoke(query, weLoc) ?: return true
                val flagArr = ReflectArray.newInstance(h.stateFlagClass, 1)
                ReflectArray.set(flagArr, 0, currentFlag)
                val state = h.queryState.invoke(regions, localPlayer, flagArr)
                if (state != null) return state.toString() == "ALLOW"
            }
            h.testBuild.invoke(query, weLoc, localPlayer, h.emptyStateFlags) == true
        } catch (e: Throwable) {
            if (!warnedFailure) {
                warnedFailure = true
                Bukkit.getLogger().log(Level.WARNING, "[EastMain] WorldGuard 保護判定に失敗したため許可扱いにします。", e)
            }
            true
        }
    }

    internal fun loadHandles(classLoader: ClassLoader): ReflectionHandles {
        val wgClass = Class.forName("com.sk89q.worldguard.WorldGuard", false, classLoader)
        val platformClass = Class.forName("com.sk89q.worldguard.internal.platform.WorldGuardPlatform", false, classLoader)
        val cfgManagerClass = Class.forName("com.sk89q.worldguard.config.ConfigurationManager", false, classLoader)
        val worldCfgClass = Class.forName("com.sk89q.worldguard.config.WorldConfiguration", false, classLoader)
        val sessionManagerClass = Class.forName("com.sk89q.worldguard.session.SessionManager", false, classLoader)
        val regionContainerClass = Class.forName("com.sk89q.worldguard.protection.regions.RegionContainer", false, classLoader)
        val regionQueryClass = Class.forName("com.sk89q.worldguard.protection.regions.RegionQuery", false, classLoader)
        val regionSetClass = Class.forName("com.sk89q.worldguard.protection.ApplicableRegionSet", false, classLoader)
        val localPlayerClass = Class.forName("com.sk89q.worldguard.LocalPlayer", false, classLoader)
        val associableClass = Class.forName("com.sk89q.worldguard.protection.association.RegionAssociable", false, classLoader)
        val stateFlagClass = Class.forName("com.sk89q.worldguard.protection.flags.StateFlag", false, classLoader)
        val wgPluginClass = Class.forName("com.sk89q.worldguard.bukkit.WorldGuardPlugin", false, classLoader)
        val bukkitAdapterClass = Class.forName("com.sk89q.worldedit.bukkit.BukkitAdapter", false, classLoader)
        val weWorldClass = Class.forName("com.sk89q.worldedit.world.World", false, classLoader)
        val weLocationClass = Class.forName("com.sk89q.worldedit.util.Location", false, classLoader)
        val emptyStateFlags = ReflectArray.newInstance(stateFlagClass, 0)
        val stateFlagArrayClass = emptyStateFlags.javaClass

        return ReflectionHandles(
            stateFlagClass = stateFlagClass,
            emptyStateFlags = emptyStateFlags,
            wgGetInstance = wgClass.getMethod("getInstance"),
            getPlatform = wgClass.getMethod("getPlatform"),
            getGlobalStateManager = platformClass.getMethod("getGlobalStateManager"),
            getWorldConfig = cfgManagerClass.getMethod("get", weWorldClass),
            useRegions = worldCfgClass.getField("useRegions"),
            getSessionManager = platformClass.getMethod("getSessionManager"),
            hasBypass = sessionManagerClass.getMethod("hasBypass", localPlayerClass, weWorldClass),
            getRegionContainer = platformClass.getMethod("getRegionContainer"),
            createQuery = regionContainerClass.getMethod("createQuery"),
            getApplicableRegions = regionQueryClass.getMethod("getApplicableRegions", weLocationClass),
            queryState = regionSetClass.getMethod("queryState", associableClass, stateFlagArrayClass),
            testBuild = regionQueryClass.getMethod("testBuild", weLocationClass, localPlayerClass, stateFlagArrayClass),
            wgPluginInst = wgPluginClass.getMethod("inst"),
            wrapPlayer = wgPluginClass.getMethod("wrapPlayer", Player::class.java),
            adaptWorld = bukkitAdapterClass.getMethod("adapt", World::class.java),
            adaptLocation = bukkitAdapterClass.getMethod("adapt", Location::class.java)
        )
    }

    private fun getOrLoadHandles(classLoader: ClassLoader): ReflectionHandles {
        val current = handles
        if (current != null) return current
        val loaded = loadHandles(classLoader)
        handles = loaded
        return loaded
    }

    internal fun resetForTest() {
        mobScaleFlag = null
        handles = null
        warnedFailure = false
    }

    internal fun getRegisteredFlagForTest(): Any? = mobScaleFlag
}
