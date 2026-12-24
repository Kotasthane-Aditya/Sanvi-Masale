import Link from "next/link";
import { Logo } from "./Logo";
import { storeName } from "@/lib/brand";

const links = [["/catalog", "All Masale"], ["/orders", "My Orders"], ["/account", "Account"]];

export function SiteFooter() {
  return (
    <footer className="mt-10 bg-brand-dark text-white print:hidden">
      <div className="mx-auto flex w-full max-w-6xl flex-col items-center gap-3 px-4 py-4 text-center sm:flex-row sm:justify-between sm:px-6 sm:text-left">
        <div className="flex flex-col items-center gap-2 sm:flex-row sm:gap-3">
          <Logo className="h-10" />
          <p className="text-xs text-white/80"><span lang="mr">अस्सल महाराष्ट्रीयन चवीष्ट मसाले</span><br />Authentic Maharashtrian spices</p>
        </div>
        <div className="sm:text-right">
          <nav aria-label="Footer" className="flex justify-center gap-5 text-sm font-semibold sm:justify-end">
            {links.map(([href, label]) => <Link key={href} href={href} className="py-1 hover:text-sun">{label}</Link>)}
          </nav>
          <p className="text-xs text-white/60">© {new Date().getFullYear()} {storeName}. All rights reserved.</p>
        </div>
      </div>
    </footer>
  );
}
