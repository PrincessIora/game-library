
export interface GameDetails {
  name: string;
  description: string;
  headerArtworkUrl: string;
  releaseDate: string | null;
  developer: string;
  publisher: string;
  genres: string;
  platforms: string;
  price: string | null;
  originalPrice: string | null;
  discountPercent: number;
}
