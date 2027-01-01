import type { MetadataRoute } from "next";
import { SITE_URL } from "@/lib/site";

// Only finished pages; placeholder routes are noindex.
export default function sitemap(): MetadataRoute.Sitemap {
  return [{ url: SITE_URL }];
}
