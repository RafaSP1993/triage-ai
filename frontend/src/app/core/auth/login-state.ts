/** What another page can tell the login page. It travels in the navigation, never in the URL. */
export interface LoginState {
  readonly notice?: string;
  readonly email?: string;
}
