/** An enum constant as words: RECIPE_CREATED reads "Recipe created". */
export const wordsOf = (constant: string) =>
  constant.charAt(0) + constant.slice(1).toLowerCase().replace(/_/g, ' ');
