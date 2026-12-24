import {percentOf} from './percent';
import {FoodReference} from '../api';

// In the language asked for, else in the first language that has a name, else by its key.
export const foodName = (food: {displayNames: Record<string, string>, catalogueKey: string}, language?: string | null): string =>
  (language ? food.displayNames[language] : undefined) ?? Object.values(food.displayNames)[0] ?? food.catalogueKey;

// "Zucker (400 kcal)"
export const describeFood = (food: FoodReference | null, language?: string | null): string => {
  if (!food) {
    return '-';
  }
  const energy = food.energyKcal === null ? '' : ' (' + Math.round(food.energyKcal) + ' kcal)';
  return foodName(food, language) + energy + (food.retired ? ', retired' : '');
};

export const formatConfidence = (confidence: number | null): string =>
  confidence === null ? '-' : percentOf(confidence, 1);
