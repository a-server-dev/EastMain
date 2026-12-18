package com.eastcompany.eastsub.eastMain.wiki;

import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.RegisteredServiceProvider;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.logging.Level;

/**
 * PlugWiki に自分のプラグインのページを送るための 1 ファイル。プラグインのソースにそのままコピーして使う。
 *
 * <ul>
 *   <li>同じサーバーの PlugWiki に渡すだけなので、API キーも Wiki の URL も要らない。
 *       PlugWiki が中継モードなら、PlugWiki がメインの Wiki へ送ってくれる</li>
 *   <li>PlugWiki のクラスを直接参照しないので、plugin.yml / paper-plugin.yml のどちらのプラグインでも動き、
 *       PlugWiki が入っていないサーバーでもエラーにならない（何もしない）</li>
 *   <li>書き込みは自分専用のスレッドで順番に行うので、メインスレッドから呼んでよい</li>
 *   <li>ページ名は root（例: "ResourcePackFlow"）からの相対名。"" は root のページそのもの</li>
 *   <li>本文の {{root}} は root に置き換わる（例: [[操作方法>{{root}}/操作方法]]）</li>
 * </ul>
 *
 * <pre>
 * // onEnable
 * wiki = new PlugWikiClient(this, getConfig().getString("wiki-root", "ResourcePackFlow"));
 * wiki.publishResources();                       // jar の wiki/ フォルダのページと画像を送る（起動直後に 1 回）
 *
 * // データが変わったとき（ショップの中身を変えた、座標を変えた など）
 * wiki.putPage("ショップ", buildShopMarkdown());
 *
 * // onDisable
 * wiki.close();
 * </pre>
 *
 * PlugWiki: https://github.com/Eigorians/PlugWiki
 */
public final class PlugWikiClient implements AutoCloseable {

    /** このファイルの版。PlugWiki の /download/PlugWikiClient.java と比べて古ければ取り直す */
    public static final String VERSION = "2";

    private static final String API = "com.eastcompany.eastsub.plugWiki.api.PlugWikiApi";
    private static final String RESOURCE_DIR = "wiki/";
    private static final List<String> IMAGE_EXTENSIONS = List.of("png", "jpg", "jpeg", "gif", "webp");

    private final Plugin plugin;
    private final String root;
    private final ExecutorService worker;
    private volatile boolean warnedMissing;

    /**
     * @param plugin 自分のプラグイン
     * @param root   このプラグインのページを置く階層（例: "ResourcePackFlow"）。設定ファイルから読めるようにしておくとよい
     */
    public PlugWikiClient(Plugin plugin, String root) {
        this.plugin = plugin;
        this.root = trimSlashes(root);
        if (this.root.isEmpty()) throw new IllegalArgumentException("root を指定してください（例: プラグイン名）");
        this.worker = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, plugin.getName() + "-PlugWiki");
            t.setDaemon(true);
            return t;
        });
    }

    /** 同じサーバーに PlugWiki があり、使えるか */
    public boolean isAvailable() {
        return provider() != null;
    }

    public String root() {
        return root;
    }

    /** root からの相対名を、Wiki のページ名にする（"" → root、"ショップ" → root/ショップ） */
    public String fullName(String name) {
        String n = trimSlashes(name);
        return n.isEmpty() ? root : root + "/" + n;
    }

    // ---- 書き込み（裏で順番に送る。すぐ戻る） ----

    /** ページを作る、または丸ごと置き換える。中身が前回と同じなら PlugWiki は書き込まない */
    public void putPage(String name, String markdown) {
        String path = fullName(name);
        String text = markdown.replace("{{root}}", root);
        submit(() -> invoke("putPage", new Class<?>[]{String.class, String.class}, path, text));
    }

    public void deletePage(String name) {
        String path = fullName(name);
        submit(() -> invoke("deletePage", new Class<?>[]{String.class}, path));
    }

    /** 画像を送る（png / jpg / gif / webp）。ページには ![説明](/files/{{root}}/ファイル名) と書く */
    public void putFile(String name, byte[] data) {
        String path = fullName(name);
        byte[] copy = data.clone();
        submit(() -> invoke("putFile", new Class<?>[]{String.class, byte[].class}, path, copy));
    }

    /**
     * jar の中の wiki/ フォルダにあるページ（.md）と画像を、まとめて送る。
     * Wiki で人が編集したページは上書きされない（人の編集を .md に取り込み、「取り込み済み」の印を書くと、また更新されるようになる）。
     * 他のプラグインの読み込みが終わってから送るよう、サーバーの最初のティックまで待つ。
     * <ul>
     *   <li>wiki/index.md → root のページ</li>
     *   <li>wiki/コマンド.md → root/コマンド</li>
     *   <li>wiki/更新履歴.md → root/更新履歴</li>
     *   <li>wiki/images/ball.png → 画像 root/images/ball.png</li>
     * </ul>
     */
    public void publishResources() {
        Bukkit.getScheduler().runTask(plugin, () -> submit(this::publishResourcesNow));
    }

    // ---- 読み取り（その場で問い合わせる。中継モードではネットワーク越しなので、メインスレッドで呼ばない） ----

    /** 今の本文。無い・PlugWiki が無いときは null */
    public String getPage(String name) {
        Object r = invoke("getPage", new Class<?>[]{String.class}, fullName(name));
        return r instanceof String s ? s : null;
    }

    /** ページの URL（ゲーム内でクリックできるリンクを出すときに）。PlugWiki が無いときは null */
    public String pageUrl(String name) {
        Object r = invoke("pageUrl", new Class<?>[]{String.class}, fullName(name));
        return r instanceof String s ? s : null;
    }

    /** 画像の URL。PlugWiki が無いときは null */
    public String fileUrl(String name) {
        Object r = invoke("fileUrl", new Class<?>[]{String.class}, fullName(name));
        return r instanceof String s ? s : null;
    }

    /** onDisable で呼ぶ。送信待ちを最大 5 秒待ってから止める */
    @Override
    public void close() {
        worker.shutdown();
        try {
            worker.awaitTermination(5, java.util.concurrent.TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    // ---- 中身 ----

    private void publishResourcesNow() {
        Path jar;
        try {
            jar = Path.of(plugin.getClass().getProtectionDomain().getCodeSource().getLocation().toURI());
        } catch (URISyntaxException | RuntimeException e) {
            plugin.getLogger().log(Level.WARNING, "[PlugWiki] jar の場所が分からないので wiki/ を送れません", e);
            return;
        }
        int pages = 0, files = 0;
        try (JarFile file = new JarFile(jar.toFile())) {
            Enumeration<JarEntry> entries = file.entries();
            while (entries.hasMoreElements()) {
                JarEntry e = entries.nextElement();
                String name = e.getName();
                if (e.isDirectory() || !name.startsWith(RESOURCE_DIR)) continue;
                String rel = name.substring(RESOURCE_DIR.length());
                String ext = rel.substring(rel.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
                try (InputStream in = file.getInputStream(e)) {
                    byte[] bytes = in.readAllBytes();
                    if (ext.equals("md")) {
                        String page = rel.substring(0, rel.length() - 3);
                        if (page.equals("index")) page = "";
                        String text = new String(bytes, StandardCharsets.UTF_8);
                        if (text.startsWith("﻿")) text = text.substring(1);
                        publishPage(fullName(page), text.replace("{{root}}", root));
                        pages++;
                    } else if (IMAGE_EXTENSIONS.contains(ext)) {
                        invoke("putFile", new Class<?>[]{String.class, byte[].class}, fullName(rel), bytes);
                        files++;
                    }
                }
            }
        } catch (IOException e) {
            plugin.getLogger().log(Level.WARNING, "[PlugWiki] wiki/ を読めませんでした", e);
            return;
        }
        if (isAvailable()) plugin.getLogger().info("[PlugWiki] " + root + " に " + pages + " ページ・画像 " + files + " 枚を送りました");
    }

    /**
     * 説明ページは publishPage で送る（Wiki で人が編集していれば、そちらが優先される）。
     * publishPage が無い古い PlugWiki には putPage で送る。
     */
    private void publishPage(String path, String text) {
        try {
            invoke("publishPage", new Class<?>[]{String.class, String.class}, path, text);
        } catch (IllegalStateException e) {
            if (!(e.getCause() instanceof NoSuchMethodException)) throw e;
            invoke("putPage", new Class<?>[]{String.class, String.class}, path, text);
        }
    }

    private void submit(Runnable task) {
        if (worker.isShutdown()) return;
        worker.execute(() -> {
            try {
                task.run();
            } catch (RuntimeException e) {
                plugin.getLogger().log(Level.WARNING, "[PlugWiki] Wiki への書き込みに失敗しました: " + e.getMessage(), e);
            }
        });
    }

    /** PlugWiki の PlugWikiApi を、クラスを参照せずに探す（プラグインの形式に関係なく見つかる） */
    private Object provider() {
        for (Class<?> service : Bukkit.getServicesManager().getKnownServices()) {
            if (!service.getName().equals(API)) continue;
            RegisteredServiceProvider<?> reg = Bukkit.getServicesManager().getRegistration(service);
            if (reg != null) return reg.getProvider();
        }
        return null;
    }

    private Object invoke(String method, Class<?>[] types, Object... args) {
        Object provider = provider();
        if (provider == null) {
            if (!warnedMissing) {
                warnedMissing = true;
                plugin.getLogger().info("[PlugWiki] PlugWiki が見つからないので、Wiki には送りません");
            }
            return null;
        }
        warnedMissing = false;
        try {
            Method m = provider.getClass().getMethod(method, types);
            return m.invoke(provider, args);
        } catch (InvocationTargetException e) {
            Throwable cause = e.getCause();
            if (cause instanceof RuntimeException re) throw re;
            throw new IllegalStateException(cause);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("PlugWiki の " + method + " を呼べません（PlugWiki が古い可能性があります）", e);
        }
    }

    private static String trimSlashes(String s) {
        String t = s == null ? "" : s.trim();
        while (t.startsWith("/")) t = t.substring(1);
        while (t.endsWith("/")) t = t.substring(0, t.length() - 1);
        return t;
    }
}
