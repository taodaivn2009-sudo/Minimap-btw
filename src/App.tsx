/**
 * @license
 * SPDX-License-Identifier: Apache-2.0
 */

export default function App() {
  return (
    <div className="min-h-screen bg-slate-950 text-slate-100 p-8 font-sans">
      <div className="max-w-4xl mx-auto space-y-6">
        <header className="border-b border-slate-800 pb-4">
          <p className="text-xs uppercase tracking-widest text-emerald-400 font-semibold">
            Minecraft 1.6.4 • Legacy Fabric • BTW CE 3.1.1 • ARM Mali-G68 / GL4ES
          </p>
          <h1 className="text-2xl font-bold mt-1">
            BTW Map System — Dual-JAR Gradle Multi-Project
          </h1>
          <p className="text-sm text-slate-400 mt-1">
            Two completely separated mods (<code>btw-map-server</code> &amp;{' '}
            <code>btw-map-client</code>) with Cave Mode, Animal &amp; Player Radar,
            Mali-G68 GL4ES batching, and automated GitHub Actions CI/CD.
          </p>
        </header>

        <section className="grid grid-cols-1 md:grid-cols-2 gap-4">
          <div className="rounded-lg border border-slate-800 bg-slate-900/70 p-5 space-y-2">
            <h2 className="text-base font-semibold text-amber-300">
              btw-map-server-1.0.0.jar
            </h2>
            <ul className="text-sm text-slate-300 space-y-1 list-disc list-inside">
              <li>Pure Fabric <code>ModInitializer</code> (no client addon enforcement)</li>
              <li>Zero client/OpenGL imports — Dedicated Server safe</li>
              <li>Opt-in <code>btwmap|hello</code> &amp; dimension-scoped <code>btwmap|pos</code></li>
              <li>Players only (never syncs animals or mobs over the network)</li>
            </ul>
          </div>

          <div className="rounded-lg border border-slate-800 bg-slate-900/70 p-5 space-y-2">
            <h2 className="text-base font-semibold text-sky-300">
              btw-map-client-1.0.0.jar
            </h2>
            <ul className="text-sm text-slate-300 space-y-1 list-disc list-inside">
              <li>Mali-G68 <code>glTexSubImage2D</code> + reusable direct ByteBuffer</li>
              <li>Single-draw-call Tessellator dot batching + cached entity radar</li>
              <li>Cave Mode (<code>AUTO/ON/OFF</code>) with anti-flicker ceiling &amp; depth shading</li>
              <li>512×512 disk regions + LRU VRAM cleanup on close + 5 Controls keybinds</li>
            </ul>
          </div>
        </section>

        <section className="rounded-lg border border-slate-800 bg-slate-900/50 p-5 text-sm text-slate-300 space-y-2">
          <h2 className="text-base font-semibold text-slate-100">Build Commands (Java 17)</h2>
          <pre className="bg-slate-950 border border-slate-800 rounded p-3 text-xs text-emerald-300 overflow-x-auto">
{`./gradlew prepareBtwDev
./gradlew build`}
          </pre>
          <p className="text-xs text-slate-400">
            See <code>README.md</code> and <code>.github/workflows/build.yml</code> for full documentation.
          </p>
        </section>
      </div>
    </div>
  );
}
